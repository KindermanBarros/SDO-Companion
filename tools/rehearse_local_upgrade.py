"""Disposable emulator only. Never install or replace a production package."""
import re
import sqlite3
import subprocess
import time
from pathlib import Path
from xml.etree import ElementTree

APP = "com.kinderman.sdo.dev"
OUT = Path("evidence")
DB = "databases/sdo.db"
COPY = Path("snapshot.db")


def adb(*args, data=None):
    return subprocess.run(["adb", *args], input=data, stdout=subprocess.PIPE,
                          check=True, timeout=120).stdout


def shell(*args):
    return adb("shell", *args).decode().strip()


def stop():
    shell("am", "force-stop", APP)


def capture(stage):
    (OUT / f"{stage}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    (OUT / f"{stage}.xml").write_bytes(adb("exec-out", "cat", "/sdcard/window.xml"))


def screen(stage, login=False):
    for _ in range(10):
        time.sleep(2)
        if "dumped" not in shell("uiautomator", "dump", "/sdcard/window.xml").lower():
            continue
        xml = adb("exec-out", "cat", "/sdcard/window.xml")
        nodes = list(ElementTree.fromstring(xml).iter("node"))
        labels = [(node.get("text", "") + node.get("content-desc", "")).upper() for node in nodes]
        launcher_stalled = "QUICKSTEP ISN'T RESPONDING" in labels
        for node, label in zip(nodes, labels):
            prompt = node.get("package") == "android" and label.strip() == "GOT IT"
            prompt = prompt or (launcher_stalled and node.get("package") == "android" and label.strip() == "WAIT")
            local = login and node.get("package") == APP and "MODO LOCAL // OFFLINE" in label
            if prompt or local:
                x, y, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                if local and stage == "restore":
                    capture("landscape-login")
                shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
                if local:
                    print(stage, "local mode selected", flush=True)
                break
        else:
            dashboard = any(node.get("package") == APP and label.strip() in {"FICHAS", "MINHAS FICHAS"}
                            for node, label in zip(nodes, labels))
            if dashboard and "SAIR" in labels and "AUTH_GATE" not in labels:
                capture(stage)
                print(stage, "dashboard visible", flush=True)
                return
            if login and any("AUTH_GATE" in label for label in labels):
                shell("input", "swipe", "520", "850", "520", "240", "400")
    capture(stage)
    raise RuntimeError(f"{stage}: dashboard unavailable")


def launch(stage):
    print(shell("am", "start", "-W", "-n", APP + "/com.kinderman.sdo.MainActivity"))
    screen(stage, login=True)


def read_db():
    stop()
    for suffix in ("", "-wal", "-shm"):
        Path(str(COPY) + suffix).unlink(missing_ok=True)
    for suffix in ("", "-wal"):
        if "sdo.db" + suffix in shell("run-as", APP, "ls", "databases").splitlines():
            Path(str(COPY) + suffix).write_bytes(adb("exec-out", "run-as", APP, "cat", DB + suffix))
    with sqlite3.connect(COPY) as conn:
        assert conn.execute("PRAGMA integrity_check").fetchone() == ("ok",)
        assert conn.execute("PRAGMA user_version").fetchone() == (38,)
        conn.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    conn.close()


def restore(data):
    stop()
    shell("run-as", APP, "rm", "-f", DB + "-wal", DB + "-shm")
    adb("shell", "-T", "run-as", APP, "tee", DB, data=data)


def check_pending():
    read_db()
    with sqlite3.connect(COPY) as conn:
        row = conn.execute("SELECT accountId, sheetId, status, desiredPayloadJson FROM sheet_intents WHERE operationId='probe'").fetchone()
        assert row == ("fixture", "hero", "PENDING", '"Draft"'), row
    conn.close()
    print("Pending edit preserved, SQLite integrity OK", flush=True)


def rotate(value):
    if int(shell("getprop", "ro.build.version.sdk")) <= 30:
        shell("settings", "put", "system", "user_rotation", value)
    else:
        shell("wm", "user-rotation", "lock", value)
    time.sleep(3)


def main():
    assert shell("getprop", "ro.kernel.qemu") == "1"
    assert APP not in shell("pm", "list", "packages", APP)
    OUT.mkdir(exist_ok=True)
    shell("settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    shell("svc", "wifi", "disable")
    shell("svc", "data", "disable")
    adb("install", "before.apk")
    launch("baseline")
    read_db()
    with sqlite3.connect(COPY) as conn:
        conn.execute("""INSERT INTO sheet_intents VALUES
            ('probe','fixture','hero','PATCH_FIELDS','field:name',NULL,4,'','"Draft"','digest','PENDING','',1,2)""")
    conn.close()
    backup = COPY.read_bytes()
    restore(backup)
    check_pending()
    adb("install", "-r", "after.apk")
    launch("upgrade")
    shell("input", "keyevent", "KEYCODE_HOME")
    shell("svc", "wifi", "enable")
    shell("svc", "data", "enable")
    launch("resume")
    check_pending()
    adb("install", "-r", "-d", "before.apk")
    launch("rollback")
    check_pending()
    adb("uninstall", APP)
    adb("install", "after.apk")
    launch("fresh")
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    rotate("1")
    screen("rotation")
    read_db()
    restore(backup)
    launch("restore")
    check_pending()


if __name__ == "__main__":
    try:
        main()
    finally:
        if OUT.exists():
            (OUT / "crash.txt").write_bytes(adb("logcat", "-b", "crash", "-d"))

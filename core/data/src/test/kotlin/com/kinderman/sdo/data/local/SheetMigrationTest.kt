package com.kinderman.sdo.data.local

import android.content.Context
import androidx.room.Room
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class SheetMigrationTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val file = "recovery.db"

    private fun openDatabase() = Room.databaseBuilder(context, AppDatabase::class.java, file)
        .addMigrations(AppDatabase.MIGRATION_37_38)
        .build()

    private fun seedLegacyDatabase() {
        val path = "/com.kinderman.sdo.data.local.AppDatabase/37.json"
        val schema = checkNotNull(javaClass.getResourceAsStream(path)).bufferedReader().use {
            JsonParser.parseReader(it).asJsonObject.getAsJsonObject("database")
        }
        context.openOrCreateDatabase(file, Context.MODE_PRIVATE, null).use { db ->
            for (entry in schema.getAsJsonArray("entities")) {
                val entity = entry.asJsonObject
                val table = entity.get("tableName").asString
                fun create(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                create(entity.get("createSql").asString)
                entity.getAsJsonArray("indices")?.forEach { create(it.asJsonObject.get("createSql").asString) }
            }
            db.execSQL("""INSERT INTO account_sheets VALUES ('a','hero',4,'{}','{"ownerId":"a"}','',0)""")
            db.execSQL("""INSERT INTO account_sheets VALUES ('b','hero',2,'{}','{"ownerId":"b"}','',0)""")
            db.execSQL(
                """INSERT INTO sheet_intents VALUES
                    ('edit','a','hero','PATCH_FIELDS','field:name',NULL,4,'','"Draft"','digest','PENDING','',1,2)""",
            )
            db.version = 37
        }
    }

    @Test
    fun pendingEditAndAccountBoundariesSurviveUpgradeAndReopen() {
        seedLegacyDatabase()
        repeat(2) {
            val database = openDatabase()
            try {
                runBlocking {
                    val pending = database.sheetIntentDao().listForSheet("a", "hero").single().toDomain()
                    assertEquals("\"Draft\"", pending.desiredPayloadJson)
                    assertEquals("PENDING", pending.status.name)
                    assertEquals(4L, pending.baseRevision)
                    assertNull(database.sheetIntentDao().get("b", "edit"))
                    assertEquals("""{"ownerId":"a"}""", database.accountSheetDao().get("a", "hero")?.confirmedJson)
                    assertEquals("""{"ownerId":"b"}""", database.accountSheetDao().get("b", "hero")?.confirmedJson)
                }
            } finally {
                database.close()
            }
        }
    }
}

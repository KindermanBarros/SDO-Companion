package com.kinderman.sdo.presentation

import android.content.Context
import android.net.Uri
import com.kinderman.sdo.domain.model.AchievementIcon
import com.kinderman.sdo.ui.AchievementSvgParser
import java.io.ByteArrayOutputStream

internal fun formatAppUserMessage(error: Throwable, fallback: String): String {
    val detail = error.localizedMessage.orEmpty()
    return if (detail.contains("PERMISSION_DENIED", ignoreCase = true)) {
        "A sessão não pôde acessar o Firebase. Entre novamente se o problema continuar."
    } else {
        detail.ifBlank { fallback }
    }
}

internal fun formatSyncFailureMessage(failures: List<Pair<String, Throwable>>): String {
    val areas = failures.joinToString { it.first }
    val details = failures.joinToString(" ") { it.second.message.orEmpty() }
    return when {
        details.contains("UNAUTHENTICATED", ignoreCase = true) ->
            "Sua autenticação expirou. Entre novamente. Alterações locais foram preservadas."
        details.contains("UNAVAILABLE", ignoreCase = true) ||
            details.contains("network", ignoreCase = true) ||
            details.contains("offline", ignoreCase = true) ->
            "Sem conexão para sincronizar $areas. Alterações locais foram preservadas."
        details.contains("PERMISSION_DENIED", ignoreCase = true) ->
            "Sem permissão para sincronizar $areas. As demais áreas continuam disponíveis e as alterações locais foram preservadas."
        else -> "Sincronização parcial em $areas. Alterações locais foram preservadas."
    }
}

internal fun readAndParseAchievementSvg(context: Context, uri: Uri): AchievementIcon {
    require(uri.scheme == "content")
    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (output.size() <= AchievementSvgParser.MAX_BYTES) {
            val remaining = AchievementSvgParser.MAX_BYTES + 1 - output.size()
            val count = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (count < 0) break
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
    return AchievementSvgParser.parse(bytes)
}

package com.kinderman.sdo.presentation.library

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
internal data class AtomicRulesDocument(
    val versao: Int = 2,
    val escopo: String = "",
    val fonte: String = "",
    @SerialName("total_regras") val totalRegras: Int = 0,
    val regras: List<AtomicRuleEntry> = emptyList(),
)

@Serializable
internal data class AtomicRuleEntry(
    val id: String,
    val caminho: String = "",
    val tipo: String = "regra",
    val texto: String = "",
    val formula: String? = null,
    val campos: Map<String, JsonElement> = emptyMap(),
    val tags: List<String> = emptyList(),
    @SerialName("ver_tambem") val verTambem: List<String> = emptyList(),
    val origem: String = "",
)

internal data class RuleBlock(
    val heading: String = "",
    val paragraphs: List<String> = emptyList(),
    val bullets: List<String> = emptyList(),
)

internal data class GameRuleTopic(
    val id: String,
    val part: String,
    val chapter: String,
    val category: String,
    val title: String,
    val summary: String = "",
    val keywords: List<String> = emptyList(),
    val formulas: List<String> = emptyList(),
    val blocks: List<RuleBlock> = emptyList(),
    val scales: List<String> = emptyList(),
    val examples: List<String> = emptyList(),
    val isQuickReference: Boolean = false,
) {
    fun effectiveKeywords(): List<String> =
        if (keywords.isNotEmpty()) keywords else GameRulesGuide.deriveKeywords(this)
}

internal object GameRulesGuide {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedTopics: List<GameRuleTopic>? = null

    val categories: List<String> = listOf(
        "Todas",
        "Combate",
        "Testes",
        "Criação & Base",
        "Recuperação & Sanidade",
        "Inventário & Carga",
        "Itens & Ofício",
        "Poderes & Arcano",
        "Deidades & Divino",
        "Viagem",
    )

    private val domainToCategory: Map<String, String> = mapOf(
        "combate" to "Combate",
        "testes_e_dificuldades" to "Testes",
        "criacao_de_personagem" to "Criação & Base",
        "racas_e_sub_racas" to "Criação & Base",
        "bem_vindo" to "Criação & Base",
        "recuperacao_sanidade_e_condicoes" to "Recuperação & Sanidade",
        "efeitos_de_insanidade" to "Recuperação & Sanidade",
        "inventario_e_carga" to "Inventário & Carga",
        "regras_gerais_de_itens" to "Itens & Ofício",
        "armas" to "Itens & Ofício",
        "armaduras_e_acessorios" to "Itens & Ofício",
        "fabricacao_e_reparo" to "Itens & Ofício",
        "implantes_e_exocorpos" to "Itens & Ofício",
        "precos_e_economia" to "Itens & Ofício",
        "magia" to "Poderes & Arcano",
        "cinzas" to "Poderes & Arcano",
        "runas" to "Poderes & Arcano",
        "corrupcao_divina" to "Deidades & Divino",
        "deidades_e_avatares" to "Deidades & Divino",
        "energia_onirica" to "Poderes & Arcano",
        "materia_onirica" to "Poderes & Arcano",
        "tamanho_viagem_e_montarias" to "Viagem",
    )

    private val prettyWords: Map<String, String> = mapOf(
        "acao" to "Ação",
        "acoes" to "Ações",
        "acessorio" to "Acessório",
        "acessorios" to "Acessórios",
        "agilidade" to "Agilidade",
        "armadura" to "Armadura",
        "armaduras" to "Armaduras",
        "basico" to "Básico",
        "basicos" to "Básicos",
        "calculo" to "Cálculo",
        "capacidade" to "Capacidade",
        "caracteristica" to "Característica",
        "caracteristicas" to "Características",
        "combate" to "Combate",
        "condicao" to "Condição",
        "condicoes" to "Condições",
        "conjuracao" to "Conjuração",
        "corrupcao" to "Corrupção",
        "criacao" to "Criação",
        "critico" to "Crítico",
        "criticos" to "Críticos",
        "definicao" to "Definição",
        "deidades" to "Deidades",
        "divina" to "Divina",
        "divinas" to "Divinas",
        "divino" to "Divino",
        "divinos" to "Divinos",
        "dominio" to "Domínio",
        "distancia" to "Distância",
        "duracao" to "Duração",
        "economia" to "Economia",
        "exaustao" to "Exaustão",
        "fabricacao" to "Fabricação",
        "funcao" to "Função",
        "heranca" to "Herança",
        "insanidade" to "Insanidade",
        "inventario" to "Inventário",
        "limiar" to "Limiar",
        "magica" to "Mágica",
        "magicas" to "Mágicas",
        "materia" to "Matéria",
        "mecanica" to "Mecânica",
        "modificacao" to "Modificação",
        "modificacoes" to "Modificações",
        "municao" to "Munição",
        "nivel" to "Nível",
        "niveis" to "Níveis",
        "oficio" to "Ofício",
        "onirica" to "Onírica",
        "onirico" to "Onírico",
        "orgao" to "Órgão",
        "orgaos" to "Órgãos",
        "padrao" to "Padrão",
        "pericia" to "Perícia",
        "pilares" to "Pilares",
        "presenca" to "Presença",
        "preco" to "Preço",
        "precos" to "Preços",
        "progressao" to "Progressão",
        "protecao" to "Proteção",
        "protecoes" to "Proteções",
        "raca" to "Raça",
        "racas" to "Raças",
        "rapida" to "Rápida",
        "rapidas" to "Rápidas",
        "reacao" to "Reação",
        "reacoes" to "Reações",
        "recuperacao" to "Recuperação",
        "reducao" to "Redução",
        "referencia" to "Referência",
        "regiao" to "Região",
        "regioes" to "Regiões",
        "resistencia" to "Resistência",
        "restricao" to "Restrição",
        "santuario" to "Santuário",
        "sub" to "Sub",
        "tabu" to "Tabu",
        "tecnica" to "Técnica",
        "tecnicas" to "Técnicas",
        "tecnologia" to "Tecnologia",
        "tecnologias" to "Tecnologias",
        "uniao" to "União",
        "vinculos" to "Vínculos",
        "ascensao" to "Ascensão",
    )

    private val lowercaseConnectors = setOf("de", "da", "do", "das", "dos", "e", "em", "a", "o", "para", "por", "com", "sem")

    private val keywordMatchers: List<Pair<String, List<String>>> = listOf(
        "Combate" to listOf("combate", "iniciativa", "turno", "rodada", "encontro"),
        "Ataque" to listOf("ataque", "atacar", "acerto", "crítico", "critico", "flanquear", "mirar", "disparo"),
        "Ações" to listOf("ação", "acoes", "ações", "reação", "reações", "movimento"),
        "Defesa" to listOf("defesa", "esquiva", "bloqueio", "proteção", "protecao", "cobertura", "pg", "pl"),
        "Dano" to listOf("dano", "ferimento", "morte", "inconsciente", "redução de dano", "letal"),
        "Testes" to listOf("teste", "rolagem", "cd", "dificuldade", "vantagem", "desvantagem", "sucesso", "falha"),
        "Condições" to listOf("condição", "condicao", "condições", "abalado", "sangramento", "atordoado", "paralisado", "envenenado"),
        "Sanidade" to listOf("sanidade", "insanidade", "trauma", "descanso", "recuperação", "recuperacao", "exaustão"),
        "Armas" to listOf("arma", "armas", "empunhadura", "munição", "municao", "recarga", "alcance"),
        "Armaduras" to listOf("armadura", "armaduras", "escudo", "acessório", "acessorio", "limite de agilidade"),
        "Itens" to listOf("item", "itens", "durabilidade", "qualidade", "sucata", "gema", "tecnologia", "implante"),
        "Carga" to listOf("carga", "inventário", "inventario", "sobrecarga", "mochila", "recipiente"),
        "Ofício" to listOf("fabricação", "fabricacao", "reparo", "forja", "ofício", "oficio", "liga", "material"),
        "Magia" to listOf("magia", "arcano", "feitiço", "conjuração", "conjuracao"),
        "Runas" to listOf("runa", "runas", "inscrição", "inscricao"),
        "Cinzas" to listOf("cinza", "cinzas", "pureza", "dose"),
        "Deidades" to listOf("deidade", "deidades", "divina", "divino", "avatar", "semideus", "arauto", "marcado", "pilar", "pilares", "tabu", "ascensão", "ascensao", "santuário", "santuario", "domínio", "dominio", "apagamento", "darno"),
        "Onírico" to listOf("onírico", "onirico", "onírica", "onirica", "corrupção", "corrupcao"),
        "Criação" to listOf("criação", "criacao", "herança", "heranca", "raça", "raca", "atributo", "conhecimento", "caminho"),
        "Viagem" to listOf("viagem", "montaria", "transporte", "tamanho", "deslocamento"),
    )

    private val categoryDefaultKeyword: Map<String, String> = mapOf(
        "Combate" to "Combate",
        "Testes" to "Testes",
        "Recuperação & Sanidade" to "Sanidade",
        "Inventário & Carga" to "Carga",
        "Deidades & Divino" to "Deidades",
        "Viagem" to "Viagem",
        "Criação & Base" to "Criação",
    )

    val featuredKeywords: List<String> = listOf("Todas") + keywordMatchers.map { it.first }

    fun deriveKeywords(topic: GameRuleTopic): List<String> {
        val haystack = buildTopicHaystack(topic)
        val matched = linkedSetOf<String>()
        categoryDefaultKeyword[topic.category]?.let { matched += it }
        keywordMatchers.forEach { (keyword, terms) ->
            if (terms.any { haystack.contains(it) }) {
                matched += keyword
            }
        }
        if (matched.isEmpty() && topic.chapter.isNotBlank()) {
            matched += topic.chapter
        }
        return matched.take(5).toList()
    }

    private fun buildTopicHaystack(topic: GameRuleTopic): String = buildString {
        append(topic.title).append(' ')
        append(topic.chapter).append(' ')
        append(topic.category).append(' ')
        append(topic.summary).append(' ')
        topic.formulas.forEach { append(it).append(' ') }
        topic.blocks.forEach { block ->
            append(block.heading).append(' ')
            block.paragraphs.forEach { append(it).append(' ') }
            block.bullets.forEach { append(it).append(' ') }
        }
        topic.scales.forEach { append(it).append(' ') }
    }.lowercase()

    fun load(context: Context): List<GameRuleTopic> {
        cachedTopics?.let { return it }
        return synchronized(this) {
            cachedTopics?.let { return it }
            val loaded = runCatching {
                context.assets.open("player_handbook_rules.json").bufferedReader().use { reader ->
                    parseAtomicRules(json.decodeFromString<AtomicRulesDocument>(reader.readText()))
                }
            }.getOrDefault(emptyList())
            cachedTopics = loaded
            loaded
        }
    }

    internal fun parseAtomicRules(doc: AtomicRulesDocument): List<GameRuleTopic> {
        if (doc.regras.isEmpty()) return emptyList()
        val grouped = groupAtomicRules(doc.regras)
        val defaultPart = doc.fonte.ifBlank { "Livro do Jogador" }
        return grouped.entries.map { (groupKey, entries) ->
            buildGameRuleTopic(groupKey, entries, defaultPart)
        }
    }

    private fun groupAtomicRules(
        entries: List<AtomicRuleEntry>,
    ): LinkedHashMap<String, MutableList<AtomicRuleEntry>> {
        val grouped = linkedMapOf<String, MutableList<AtomicRuleEntry>>()
        entries.forEach { entry ->
            val segments = entry.caminho.split('.').filter(String::isNotBlank)
            val key = when {
                segments.size >= 2 -> "${segments[0]}.${segments[1]}"
                entry.origem.isNotBlank() -> entry.origem
                else -> entry.id
            }
            grouped.getOrPut(key) { mutableListOf() }.add(entry)
        }
        return grouped
    }

    private fun buildGameRuleTopic(
        groupKey: String,
        entries: List<AtomicRuleEntry>,
        defaultPart: String,
    ): GameRuleTopic {
        val segments = groupKey.split('.').filter(String::isNotBlank)
        val domainSlug = segments.firstOrNull().orEmpty()
        val topicSlug = segments.getOrNull(1) ?: domainSlug
        val formulas = extractFormulas(entries)
        val ruleLines = entries.distinctTextByType("regra")
        val quickRefLines = entries.distinctTextByType("referencia")
        val tableLines = entries.filter { it.tipo == "tabela" }.mapNotNull(::formatTableEntry).distinct()
        val exampleLines = entries.distinctTextByType("exemplo")

        val blocks = buildList {
            if (ruleLines.isNotEmpty()) add(RuleBlock(heading = "Regras", bullets = ruleLines))
            if (quickRefLines.isNotEmpty()) add(RuleBlock(heading = "Referência rápida", bullets = quickRefLines))
        }
        val summary = ruleLines.firstOrNull()
            ?: formulas.firstOrNull()
            ?: quickRefLines.firstOrNull()
            ?: tableLines.firstOrNull().orEmpty()

        val baseTopic = GameRuleTopic(
            id = groupKey,
            part = defaultPart,
            chapter = formatSlug(domainSlug),
            category = domainToCategory[domainSlug] ?: formatSlug(domainSlug).ifBlank { "Regras" },
            title = formatSlug(topicSlug),
            summary = summary,
            formulas = formulas,
            blocks = blocks,
            scales = tableLines,
            examples = exampleLines,
            isQuickReference = entries.all { it.tipo == "referencia" },
        )
        val explicitTags = entries.flatMap { it.tags }
            .filter { raw -> raw.isNotBlank() && !raw.trim().startsWith("parte_", ignoreCase = true) }
            .map(::formatSlug)
            .filter { tag -> tag.isNotBlank() && tag.length <= MAX_RULE_KEYWORD_LENGTH }
            .distinct()
        val mergedKeywords = (deriveKeywords(baseTopic) + explicitTags).distinct().take(4)
        return baseTopic.copy(keywords = mergedKeywords)
    }

    private const val MAX_RULE_KEYWORD_LENGTH = 22

    private fun extractFormulas(entries: List<AtomicRuleEntry>): List<String> =
        entries.mapNotNull { entry ->
            val formula = entry.formula?.trim().orEmpty()
            when {
                formula.isNotBlank() -> formatFormulaWithText(entry.texto, formula)
                entry.tipo == "formula" && entry.texto.isNotBlank() -> entry.texto.trim()
                else -> null
            }
        }.distinct()

    private fun formatFormulaWithText(text: String, formula: String): String =
        if (text.isNotBlank() && !text.contains(formula)) "$text ($formula)" else formula

    private fun List<AtomicRuleEntry>.distinctTextByType(tipo: String): List<String> =
        filter { it.tipo == tipo && it.texto.isNotBlank() }.map { it.texto.trim() }.distinct()

    private fun formatTableEntry(entry: AtomicRuleEntry): String? {
        if (entry.campos.isEmpty()) return entry.texto.trim().takeIf(String::isNotBlank)
        val entryLabel = elementText(entry.campos["entrada"])
        val rest = entry.campos.entries
            .filter { it.key != "entrada" }
            .mapNotNull { (k, v) ->
                val text = elementText(v)
                if (text.isBlank()) null
                else if (k == "valor_ou_descricao") text
                else "${formatSlug(k)}: $text"
            }
        return when {
            entryLabel.isNotBlank() && rest.isNotEmpty() -> "$entryLabel — ${rest.joinToString(" • ")}"
            entryLabel.isNotBlank() -> entryLabel
            rest.isNotEmpty() -> rest.joinToString(" • ")
            else -> entry.texto.trim().takeIf(String::isNotBlank)
        }
    }

    private fun elementText(element: JsonElement?): String = when (element) {
        null, is JsonNull -> ""
        is JsonPrimitive -> element.contentOrNull.orEmpty().trim()
        is JsonArray -> element.map(::elementText).filter(String::isNotBlank).joinToString(", ")
        is JsonObject -> element.entries.mapNotNull { (k, v) ->
            val txt = elementText(v)
            if (txt.isBlank()) null else "${formatSlug(k)}: $txt"
        }.joinToString(" • ")
    }

    private fun formatSlug(raw: String): String {
        val parts = raw.trim().split('_', '-').filter(String::isNotBlank)
        if (parts.isEmpty()) return ""
        return parts.mapIndexed { idx, token ->
            val lower = token.lowercase()
            prettyWords[lower]
                ?: if (idx > 0 && lower in lowercaseConnectors) lower
                else lower.replaceFirstChar { it.uppercase() }
        }.joinToString(" ")
    }
}

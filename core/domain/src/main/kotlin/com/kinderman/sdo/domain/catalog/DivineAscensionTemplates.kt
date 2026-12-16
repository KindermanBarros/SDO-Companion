package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.DivineAscensionDraft
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineTier

/** Authoritative guidance for one of Nulvara's four Divine Pillars. */
data class DivinePillarInfo(
    val pillar: DivinePillarKind,
    val shortTitle: String,
    val summary: String,
    val mechanicalImpact: String,
)

/** Curated archetype template that pre-populates the guided Divine Ascension flow. */
data class DivineAscensionTemplate(
    val id: String,
    val title: String,
    val tagline: String,
    val dominio: String,
    val santuario: String,
    val postura: String,
    val linhaDePensamento: String,
    val tabu: String,
    val suggestedPillars: DivinePillars,
    val starterPassiveIds: List<String>,
    val starterActIds: List<String>,
)

object DivinePillarGuide {
    val entries: Map<DivinePillarKind, DivinePillarInfo> = mapOf(
        DivinePillarKind.ASPECTO to DivinePillarInfo(
            pillar = DivinePillarKind.ASPECTO,
            shortTitle = "Corpo, sentidos e feitos sobre-humanos",
            summary = "Mede o quão além dos limites mortais sua forma e percepção operam em cena.",
            mechanicalImpact = "Regula feitos físicos, sensoriais e mentais divinos (CD de resistência contra efeitos diretos: 15 + Aspecto + PD extras).",
        ),
        DivinePillarKind.DOMINIO to DivinePillarInfo(
            pillar = DivinePillarKind.DOMINIO,
            shortTitle = "Autoridade sobre o conceito governado",
            summary = "Define o alcance para Criar, Preservar, Destruir, Alterar ou Saber sobre seu Domínio.",
            mechanicalImpact = "Define a dificuldade de resistência de PJs contra seus Atos de Domínio: CD = 15 + Domínio + PD extras.",
        ),
        DivinePillarKind.SANTUARIO to DivinePillarInfo(
            pillar = DivinePillarKind.SANTUARIO,
            shortTitle = "Poder no território sagrado e proteção",
            summary = "Representa o domínio sobre seu refúgio consagrado, templos ou âncora planar.",
            mechanicalImpact = "Concede supremacia defensiva e critério de desempate em choques divinos dentro do próprio Santuário.",
        ),
        DivinePillarKind.PRESENCA to DivinePillarInfo(
            pillar = DivinePillarKind.PRESENCA,
            shortTitle = "Densidade espiritual e rede de vínculos",
            summary = "Determina quantas Âncoras, Arautos, Avatares e Receptáculo você sustenta sem sobrecarga.",
            mechanicalImpact = "Capacidade de Vínculos = 2 × Presença (Âncora = 1, Avatar/Receptáculo = 2; excesso custa 1 PD/cena por ponto).",
        ),
    )

    fun info(pillar: DivinePillarKind): DivinePillarInfo = entries.getValue(pillar)

    fun rankLabel(level: Int): String = when (level.coerceIn(0, 5)) {
        0 -> "Latente"
        1 -> "Centelha"
        2 -> "Sólido"
        3 -> "Soberano"
        4 -> "Mítico"
        else -> "Pleno"
    }

    fun rankDescription(pillar: DivinePillarKind, level: Int): String = when (level.coerceIn(0, 5)) {
        0 -> "Sem foco dedicado em ${pillar.label}: atua apenas por sinais mínimos ou apoiado nos demais Pilares."
        1 -> "Escala pessoal/local: manifestações focadas em si, em um alvo próximo ou em uma sala."
        2 -> "Escala de distrito ou cena ampla: autoridade confiável sobre uma praça, navio ou pequeno refúgio."
        3 -> "Escala regional: influencia bairros inteiros, rotas ou múltiplas cenas ligadas ao conceito."
        4 -> "Escala mítica (teto de Deus Menor): molda cidades, províncias ou feitos memoráveis na crônica."
        else -> "Escala plena (Deus Maior): impacto continental ou planar capaz de reescrever leis locais."
    }

    val scaleLegend: List<Pair<String, String>> = listOf(
        "0 · Latente" to "Foco mínimo; depende de outros Pilares.",
        "1 · Centelha" to "Alcance pessoal ou imediato.",
        "2 · Sólido" to "Escala de cena ampla ou distrito.",
        "3 · Soberano" to "Autoridade regional consistente.",
        "4 · Mítico" to "Teto de Deus Menor; escala de cidade/província.",
        "5 · Pleno" to "Exclusivo de Deus Maior; escala continental/planar.",
    )
}

object DivineAscensionTemplates {
    val entries: List<DivineAscensionTemplate> = listOf(
        DivineAscensionTemplate(
            id = "template.senhor_bruma",
            title = "Guardião da Bruma",
            tagline = "Ocultação, refúgio e proteção silenciosa sob nevoeiro.",
            dominio = "Bruma",
            santuario = "Cais Velado onde nenhum mapa não convidado encontra o caminho",
            postura = "Preservação",
            linhaDePensamento = "Esconder o que é frágil até que o mundo seja digno de encontrá-lo.",
            tabu = "Jamais revelar ou trair quem busca proteção sob seu Domínio",
            suggestedPillars = DivinePillars(aspecto = 1, dominio = 3, santuario = 2, presenca = 2),
            starterPassiveIds = listOf("preset.dominio.pulso_do_conceito", "preset.santuario.caminho_velado"),
            starterActIds = listOf("act.dominio.moldar_menor", "act.santuario.abrigo_consagrado"),
        ),
        DivineAscensionTemplate(
            id = "template.forja_cinzas",
            title = "Artesão das Cinzas",
            tagline = "Reconstrução, têmpera e sobrevivência a partir de ruínas.",
            dominio = "Forja",
            santuario = "Antiga forja subterrânea cujo braseiro nunca se apaga",
            postura = "Reforja",
            linhaDePensamento = "Nada está verdadeiramente perdido enquanto puder ser temperado em propósito novo.",
            tabu = "Jamais desperdiçar ou profanar a essência do próprio Domínio",
            suggestedPillars = DivinePillars(aspecto = 2, dominio = 3, santuario = 2, presenca = 1),
            starterPassiveIds = listOf("preset.aspecto.carne_imortal", "preset.dominio.selo_de_origem"),
            starterActIds = listOf("act.aspecto.feito_sobrehumano", "act.dominio.moldar_menor"),
        ),
        DivineAscensionTemplate(
            id = "template.pastor_sono",
            title = "Pastor do Último Sono",
            tagline = "Passagem digna, memória preservada e vigília contra abusos.",
            dominio = "Último Sono",
            santuario = "Bosque de lápides silenciosas à margem das estradas de Nulvara",
            postura = "Testemunho",
            linhaDePensamento = "Cada nome pronunciado em despedida merece travessia sem correntes.",
            tabu = "Jamais negar descanso final a quem pede o encerramento de seu ciclo",
            suggestedPillars = DivinePillars(aspecto = 1, dominio = 2, santuario = 2, presenca = 3),
            starterPassiveIds = listOf("preset.aspecto.memoria_de_ferro", "preset.presenca.sussurro_das_ancoras"),
            starterActIds = listOf("act.presenca.bencao_vinculo", "act.dominio.decreto_conceitual"),
        ),
        DivineAscensionTemplate(
            id = "template.juiz_juramentos",
            title = "Juiz dos Juramentos",
            tagline = "Pactos vinculantes, dívidas sagradas e autoridade social.",
            dominio = "Juramentos",
            santuario = "Salão de pedra onde toda palavra selada ecoa até ser cumprida",
            postura = "Cobrança",
            linhaDePensamento = "A palavra empenhada é o único chão firme em um continente partido.",
            tabu = "Jamais quebrar um juramento ou barganha selada em seu nome",
            suggestedPillars = DivinePillars(aspecto = 2, dominio = 2, santuario = 1, presenca = 3),
            starterPassiveIds = listOf("preset.aspecto.voz_de_gravidade", "preset.presenca.peso_do_nome"),
            starterActIds = listOf("act.presenca.bencao_vinculo", "act.dominio.moldar_menor"),
        ),
        DivineAscensionTemplate(
            id = "template.soberano_tempestade",
            title = "Soberano da Tempestade",
            tagline = "Força avassaladora, provação e manifestação direta.",
            dominio = "Tempestade",
            santuario = "Torre costeira varrida por relâmpagos perpétuos",
            postura = "Provação",
            linhaDePensamento = "Somente o que resiste ao vendaval merece permanecer de pé.",
            tabu = "Jamais recuar diante de um desafio aberto à autoridade do seu Domínio",
            suggestedPillars = DivinePillars(aspecto = 3, dominio = 3, santuario = 1, presenca = 1),
            starterPassiveIds = listOf("preset.aspecto.passo_entre_fendas", "preset.dominio.toque_soberano"),
            starterActIds = listOf("act.aspecto.feito_sobrehumano", "act.dominio.decreto_conceitual"),
        ),
        DivineAscensionTemplate(
            id = "template.guardiao_limiar",
            title = "Sentinela do Limiar",
            tagline = "Fronteiras invioláveis, vigilância territorial e rotas seguras.",
            dominio = "Limiar",
            santuario = "Encruzilhada muralhada que guarda a passagem entre regiões",
            postura = "Vigilância",
            linhaDePensamento = "Quem guarda a porta decide o que entra e o que jamais retorna.",
            tabu = "Jamais recusar abrigo a quem invoca legitimamente seu Santuário",
            suggestedPillars = DivinePillars(aspecto = 2, dominio = 2, santuario = 3, presenca = 1),
            starterPassiveIds = listOf("preset.santuario.olhos_das_paredes", "preset.aspecto.olhar_sem_veu"),
            starterActIds = listOf("act.santuario.abrigo_consagrado", "act.aspecto.sinal_corporal"),
        ),
    )

    fun find(id: String): DivineAscensionTemplate? = entries.firstOrNull { it.id == id }

    /**
     * Applies a curated template onto an ascension draft.
     * For [DivineTier.LESSER_GOD], optionally seeds the 8-point suggested pillars and starter presets
     * when the draft does not yet have user-defined pillars/capabilities.
     * For [DivineTier.GREATER_GOD], never alters prior permanent pillars.
     */
    fun applyToDraft(
        draft: DivineAscensionDraft,
        template: DivineAscensionTemplate,
        targetTier: DivineTier,
        applySuggestedPillars: Boolean = targetTier == DivineTier.LESSER_GOD && draft.pillars.totalPoints == 0,
        applyStarterCapabilities: Boolean = true,
    ): DivineAscensionDraft {
        val nextPillars = if (targetTier == DivineTier.LESSER_GOD && applySuggestedPillars) {
            template.suggestedPillars
        } else {
            draft.pillars
        }
        val hasFilledPassives = draft.passiveCapabilities.any { it.name.isNotBlank() || it.description.isNotBlank() }
        val nextPassives = if (applyStarterCapabilities && !hasFilledPassives) {
            template.starterPassiveIds
                .mapNotNull { id -> DivinePassiveCatalog.presets.firstOrNull { it.id == id }?.toCapability() }
                .ifEmpty { draft.passiveCapabilities }
        } else {
            draft.passiveCapabilities
        }
        val hasFilledActs = draft.domainActs.any { it.name.isNotBlank() || it.description.isNotBlank() }
        val nextActs = if (applyStarterCapabilities && !hasFilledActs) {
            template.starterActIds
                .mapNotNull { id -> DivineDomainActCatalog.presets.firstOrNull { it.id == id }?.toActDraft() }
                .ifEmpty { draft.domainActs }
        } else {
            draft.domainActs
        }
        return draft.copy(
            dominio = template.dominio,
            santuario = template.santuario,
            postura = template.postura,
            linhaDePensamento = template.linhaDePensamento,
            tabu = template.tabu,
            pillars = nextPillars,
            passiveCapabilities = nextPassives,
            domainActs = nextActs,
        )
    }
}

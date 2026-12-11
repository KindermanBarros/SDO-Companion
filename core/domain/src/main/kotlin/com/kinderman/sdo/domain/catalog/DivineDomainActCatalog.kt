package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.DivineAscensionActDraft
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.Execution
import com.kinderman.sdo.domain.model.ExecutionKind
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.RangeBand
import com.kinderman.sdo.domain.model.RangeSpec
import com.kinderman.sdo.domain.model.Source
import com.kinderman.sdo.domain.model.SpendableResource
import java.util.UUID

/**
 * Curated SDO Domain Act presets aligned with Nulvara's four-Pillar divine hierarchy
 * (0 PD Signals, 1-2 PD Lesser Acts, 3-4 PD Greater Acts, 5 PD Mythic Acts, 7 PD Erasure).
 */
data class DivineDomainActPreset(
    val id: String,
    val name: String,
    val pillar: DivinePillarKind,
    val costPd: Int,
    val executionKind: ExecutionKind,
    val rangeBand: RangeBand,
    val durationKind: DurationKind,
    val description: String,
) {
    fun toActDraft(): DivineAscensionActDraft = DivineAscensionActDraft(
        id = UUID.randomUUID().toString(),
        name = name,
        costPd = costPd,
        executionKind = executionKind,
        rangeBand = rangeBand,
        durationKind = durationKind,
        description = description,
    )

    fun toCanonicalAbility(): Ability = Ability(
        id = "divine-act:${UUID.randomUUID()}",
        name = name,
        kind = AbilityKind.POWER,
        source = Source.narrative(NarrativeSourceId("divine-ascension")),
        execution = Execution(executionKind),
        range = RangeSpec(rangeBand),
        duration = Duration(durationKind),
        cost = AbilityCost.PowerCost(
            amount = costPd.coerceAtLeast(0),
            resource = SpendableResource.PD,
            isDivineOrLuckBased = true,
        ),
        effect = description,
    )
}

object DivineDomainActCatalog {
    val presets: List<DivineDomainActPreset> = listOf(
        // --- ASPECTO (4) ---
        DivineDomainActPreset(
            id = "act.aspecto.sinal_corporal",
            name = "Sinal da Forma Soberana",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Manifesta um traço visível de sua natureza divina (olhos luminosos, voz ressonante ou postura inabalável), impondo respeito imediato sobre mortais comuns.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.feito_sobrehumano",
            name = "Feito de Aspecto",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Realiza uma façanha física, sensorial ou mental acima dos limites mortais (partir aço comum, saltar um abismo ou ler a cena inteira em um instante).",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.forma_mitica",
            name = "Despertar da Forma Mítica",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Assume plenamente sua silhueta divina durante a cena, ignorando terrenos difíceis mundanos e ganhando autoridade direta para feitos colossais de Aspecto.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.golpe_incontornavel",
            name = "Sentença Corporal",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Instant,
            description = "Desfere uma intervenção física mítica que altera permanentemente uma estrutura ou derrota instantaneamente forças mortais na área; alvos relevantes resistem com CD 15 + Aspecto.",
        ),
        // --- DOMINIO (5) ---
        DivineDomainActPreset(
            id = "act.dominio.sinal_conceitual",
            name = "Presságio do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Scene,
            description = "Evoca um sinal sutil e inofensivo do próprio conceito ao redor (bruma leve, faíscas, silêncio súbito ou cheiro característico) sem alterar dano ou proteções.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.moldar_menor",
            name = "Moldar Domínio (Menor)",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Cria, altera ou preserva uma manifestação local do seu Domínio na cena (cobrir uma sala, selar uma passagem ou purificar um objeto).",
        ),
        DivineDomainActPreset(
            id = "act.dominio.decreto_conceitual",
            name = "Decreto do Domínio (Maior)",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Long,
            durationKind = DurationKind.Scene,
            description = "Impõe uma regra conceitual do seu Domínio sobre toda a cena ou um alvo específico; criaturas resistentes testam contra CD 15 + Domínio.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.milagre_mitico",
            name = "Milagre Mítico do Conceito",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Reescreve profundamente o estado do seu Domínio em escala regional (erguer uma tempestade duradoura, curar uma praga inteira ou ruir uma fortaleza).",
        ),
        DivineDomainActPreset(
            id = "act.dominio.apagamento",
            name = "Apagamento Conceitual",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 7,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Ato exclusivo de Deus Maior: suprime ou apaga permanentemente um alvo, memória coletiva ou Deus Menor derrotado sob o peso absoluto do seu Domínio.",
        ),
        // --- SANTUARIO (4) ---
        DivineDomainActPreset(
            id = "act.santuario.sinal_limiar",
            name = "Voz do Limiar",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Percebe instantaneamente quem cruza os limites do seu Santuário e pode projetar um aviso audível aos visitantes.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.abrigo_consagrado",
            name = "Abrigo Consagrado",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Estende temporariamente as leis do seu Santuário sobre o local atual, protegendo aliados contra efeitos ambientais e hostilidade mortal menor.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.banimento_limiar",
            name = "Expulsão do Santuário",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 3,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Instant,
            description = "Quando uma criatura viola seu Santuário ou ataca um protegido, expele o invasor para fora das fronteiras consagradas (resistência CD 15 + Santuário).",
        ),
        DivineDomainActPreset(
            id = "act.santuario.portal_sagrado",
            name = "Fenda para o Santuário",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 4,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Scene,
            description = "Abre uma passagem direta entre o local atual e o coração do seu Santuário para si e aliados voluntários.",
        ),
        // --- PRESENCA (4) ---
        DivineDomainActPreset(
            id = "act.presenca.sussurro_ancora",
            name = "Sussurro pela Âncora",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Envia uma mensagem breve, presságio ou sensação diretamente a um de seus Arautos ou Âncoras, independentemente da distância.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.bencao_vinculo",
            name = "Bênção de Presença",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 1,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Canaliza seu poder através de um Arauto ou Âncora para conceder proteção decisiva ou inspiração imediata em um teste crítico.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.epifania_avassaladora",
            name = "Epifania Avassaladora",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Irradia sua Presença divina em força total, compelindo criaturas hostis na área a hesitarem ou recuarem diante de sua autoridade (CD 15 + Presença).",
        ),
        DivineDomainActPreset(
            id = "act.presenca.intervencao_direta",
            name = "Intervenção Direta",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Scene,
            description = "Projeta uma manifestação direta de sua Presença em Nulvara através de uma Âncora ou Santuário, agindo em cena mesmo sob Restrição Material.",
        ),
    )

    fun availableForMaxCost(maxPd: Int): List<DivineDomainActPreset> =
        presets.filter { it.costPd <= maxPd }
}

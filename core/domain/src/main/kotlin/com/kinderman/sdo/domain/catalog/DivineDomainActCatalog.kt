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
 * Curated SDO Domain Act presets inspired by Nobilis's seven Miracle classes
 * (Ghost Miracle, Divination, Preservation, Creation, Destruction of Property,
 * Mastery/Change, Gating & Word of Command) aligned with SDO's PD scale (0..7 PD).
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
        // --- ASPECTO (5) ---
        DivineDomainActPreset(
            id = "act.aspecto.sinal_corporal",
            name = "Sinal da Forma Soberana",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Milagre Fantasma de Aspecto: manifesta sua aura mítica (olhos de brasa, voz que faz vidros vibrarem ou silhueta impossível), impondo reverência imediata sobre mortais.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.feito_sobrehumano",
            name = "Feito Sobre-Humano",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Realiza uma façanha física, sensorial ou mental acima dos limites mortais: partir aço com as mãos nuas, correr sobre a água, saltar um abismo ou decifrar uma batalha inteira em um segundo.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.perfeicao_absoluta",
            name = "Perfeição Impossível",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Executa uma arte, combate, estratégia ou argumento com maestria divina incontestável — nenhum mortal comum consegue superar ou igualar o resultado durante a cena.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.forma_mitica",
            name = "Despertar da Forma Mítica",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Assume plenamente sua silhueta divina na cena: ignora barreiras mundanas, age em escala lendária e conquista autoridade direta para feitos colossais de Aspecto.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.golpe_incontornavel",
            name = "Sentença Corporal",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Instant,
            description = "Desfere uma intervenção física mítica que parte muralhas, derruba hostes mortais inteiras ou impõe um golpe inevitável; alvos relevantes resistem com CD 15 + Aspecto.",
        ),

        // --- DOMINIO (8 — Milagre Fantasma, Adivinhação, Preservação, Criação, Destruição de Propriedade, Maestria, Milagre Mítico, Apagamento) ---
        DivineDomainActPreset(
            id = "act.dominio.sinal_conceitual",
            name = "Milagre Fantasma do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Scene,
            description = "Evoca ecos e maravilhas livres do próprio conceito ao redor (nevoeiro vivo, faíscas obedientes, silêncio súbito ou aroma inconfundível) sem alterar dano ou proteções.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.adivinhacao",
            name = "Adivinhação do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Consulta diretamente o próprio conceito para saber a localização, estado, passado recente ou fraqueza de qualquer instância ligada ao seu Domínio na região.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.preservacao",
            name = "Preservação Maior",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 2,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Recusa que algo ligado ao seu Domínio se quebre, acabe ou morra: prolonga a noite, mantém uma relíquia indestrutível ou sustenta um aliado vivo além de ferimentos fatais até o fim da cena.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.moldar_menor",
            name = "Criação Menor do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Traz seu Domínio à existência do nada em escala de cena: conjura chamas, tempestade local, lâmina conceitual, ponte de sombras ou selo vivo sob seu controle.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.destruicao_propriedade",
            name = "Destruição de Propriedade",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Arranca uma propriedade inteira de um alvo ou cena sem destruí-lo fisicamente (tirar da lâmina o corte, dos olhos a visão, da tropa a coragem ou do fogo o calor); resistência CD 15 + Domínio.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.decreto_conceitual",
            name = "Maestria & Decreto do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Long,
            durationKind = DurationKind.Scene,
            description = "Impõe sua Coroa de Maestria sobre o conceito em toda a cena — abre as águas, inverte uma lei natural do Domínio ou submete fenômenos e criaturas ligadas a ele; resistência CD 15 + Domínio.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.milagre_mitico",
            name = "Criação ou Transmutação Mítica",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Reescreve profundamente o estado do seu Domínio em escala regional: fazer o sol nascer à meia-noite, erguer uma fortaleza viva, extinguir uma praga ou transformar um vale inteiro.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.apagamento",
            name = "Palavra de Apagamento",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 7,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Ato supremo exclusivo de Deus Maior: suprime ou apaga permanentemente da existência um alvo, memória coletiva, linhagem ou Deus Menor derrotado sob o peso absoluto do seu Domínio.",
        ),

        // --- SANTUARIO (5) ---
        DivineDomainActPreset(
            id = "act.santuario.sinal_limiar",
            name = "Voz do Limiar",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Percebe instantaneamente quem cruza os limites do seu Santuário e projeta sua voz ou sinal por toda a extensão do território consagrado.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.remodelar_chancel",
            name = "Moldar o Santuário",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Reorganiza arquitetura, clima, luz, corredores ou distâncias dentro do próprio Santuário à vontade, criando salões, labirintos ou abrindo passagens imediatas.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.abrigo_consagrado",
            name = "Projeção da Lei do Santuário",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Estende temporariamente as leis conceituais do seu Santuário sobre o local atual em Nulvara, impondo sua regra de abrigo, verdade ou proteção sobre a cena.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.banimento_limiar",
            name = "Expulsão Soberana",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 3,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Instant,
            description = "Quando alguém viola seu Santuário ou agride um protegido, arranca o invasor para fora das fronteiras consagradas (resistência CD 15 + Santuário).",
        ),
        DivineDomainActPreset(
            id = "act.santuario.portal_sagrado",
            name = "Portal de Mundos",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 4,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Scene,
            description = "Milagre de Gating: rasga uma passagem direta entre o local atual, o coração do seu Santuário ou outro limiar ligado ao seu Domínio para você e aliados voluntários.",
        ),

        // --- PRESENCA (6) ---
        DivineDomainActPreset(
            id = "act.presenca.sussurro_ancora",
            name = "Sussurro pela Âncora",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Envia uma mensagem clara, visão breve ou presságio diretamente a qualquer Arauto ou Âncora, independentemente da distância entre mundos.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.bencao_vinculo",
            name = "Investidura de Presença",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 1,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Derrama seu poder através de um Arauto ou Âncora para conceder proteção decisiva, inspiração milagrosa ou estabilidade espiritual em um momento crítico.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.chamado_do_conceito",
            name = "Convocar Vínculo",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Puxa instantaneamente uma Âncora, relíquia vinculada ou Arauto voluntário até a sua presença através do fio espiritual, ignorando distâncias mundanas.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.epifania_avassaladora",
            name = "Epifania Terrível ou Gloriosa",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Revela sua verdadeira grandeza conceitual na cena, dobrando joelhos, quebrando formações inimigas ou silenciando conflitos sob sua autoridade (CD 15 + Presença).",
        ),
        DivineDomainActPreset(
            id = "act.presenca.palavra_de_comando",
            name = "Palavra de Comando",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 4,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Profere um mandamento soberano único ligado ao seu Domínio ('Ajoelhem-se', 'Soltem as armas', 'Esqueçam este nome'); alvos relevantes resistem com CD 15 + Presença.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.intervencao_direta",
            name = "Manifestação Plena pela Âncora",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Scene,
            description = "Desce diretamente em cena através de uma Âncora ou Santuário em força total, agindo livremente em Nulvara mesmo sob Restrição Material.",
        ),
    )

    fun availableForMaxCost(maxPd: Int): List<DivineDomainActPreset> =
        presets.filter { it.costPd <= maxPd }
}

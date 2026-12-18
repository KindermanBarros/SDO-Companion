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
 * Curated SDO Domain Act presets (30 total: 7 Aspecto, 9 Domínio, 7 Santuário, 7 Presença)
 * rewritten around Nobilis's Miracle taxonomy (Ghost Miracle, Divination, Preservation,
 * Creation, Destruction of Property, Mastery/Change, Gating, Word of Command & Erasure)
 * and calibrated to SDO's PD economy (0..7 PD) and DC = 15 + Pillar + extra PD.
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
        // --- ASPECTO (7) ---
        DivineDomainActPreset(
            id = "act.aspecto.sinal_corporal",
            name = "Sinal Corporal",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Altera deliberadamente um traço físico menor do Receptáculo na cena (olhos em brasa, voz ressoante, vestes impecáveis sem sangue ou poeira, postura impossivelmente leve) sem causar dano.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.feito_sobrehumano",
            name = "Feito Além da Carne",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Executa um ato físico ou sensorial impossível para mortais: partir aço com as mãos nuas, saltar um abismo, correr sobre a água ou memorizar uma biblioteca em segundos.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.reacao_impossivel",
            name = "Desvio do Destino",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 1,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Em um lampejo fora do tempo mortal, apara um projétil no ar, escapa de uma explosão à queima-roupa ou intercepta um golpe fatal destinado a um aliado próximo.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.perfeicao_absoluta",
            name = "Obra de Perfeição",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Atua com maestria divina absoluta em combate, arte, retórica ou estratégia durante a cena: nenhum mortal comum consegue superar ou igualar sua execução.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.forma_mitica",
            name = "Despertar da Forma Mítica",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Revela sua silhueta divina em plena glória na cena: ignora terreno e barreiras mundanas, move-se em escala lendária e conquista autoridade direta para feitos colossais.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.recusar_morte",
            name = "Recusar o Fim",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 4,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Scene,
            description = "Quando o Receptáculo sofreria queda, mutilação ou banimento imediato, sua vontade se recusa a ceder: você permanece de pé e operacional até o encerramento da cena.",
        ),
        DivineDomainActPreset(
            id = "act.aspecto.golpe_incontornavel",
            name = "Sentença Corporal",
            pillar = DivinePillarKind.ASPECTO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Instant,
            description = "Desfere uma intervenção física mítica capaz de fender muralhas, varrer batalhões mortais inteiros ou impor um golpe inevitável; alvos relevantes resistem com CD 15 + Aspecto.",
        ),

        // --- DOMINIO (9) ---
        DivineDomainActPreset(
            id = "act.dominio.sinal_conceitual",
            name = "Milagre Fantasma",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Scene,
            description = "Manifesta ativamente um floreio livre do seu Domínio na cena (chamas que dançam sem queimar, sombras vivas, bruma súbita ou silêncio teatral) sem causar dano direto.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.adivinhacao",
            name = "Adivinhação do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Interroga diretamente seu conceito para descobrir a localização, origem, fraqueza ou passado recente de qualquer instância ligada ao seu Domínio na região.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.preservacao",
            name = "Preservação Soberana",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 2,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Impede que algo ligado ao seu Domínio acabe, quebre ou morra: prolonga a noite, torna uma relíquia indestrutível ou mantém um aliado vivo além de ferimentos fatais na cena.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.moldar_menor",
            name = "Criação do Domínio",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Cria seu Domínio a partir do nada em escala de cena: ergue muralhas de bruma, forja uma arma conceitual, convoca uma tempestade local ou preenche o campo com seu elemento.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.destruicao_propriedade",
            name = "Roubar Propriedade",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Arranca uma única propriedade de um alvo ou cena sem destruí-lo fisicamente (tirar da espada o corte, dos olhos a visão, do fogo o calor ou do exército a coragem); CD 15 + Domínio.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.decreto_conceitual",
            name = "Decreto de Maestria",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Long,
            durationKind = DurationKind.Scene,
            description = "Assume comando absoluto sobre como seu Domínio se comporta na cena: abre as águas, dobra o metal inimigo, inverte uma lei natural ou subjuga fenômenos ligados ao conceito (CD 15 + Domínio).",
        ),
        DivineDomainActPreset(
            id = "act.dominio.transmutacao_conceitual",
            name = "Transmutação de Essência",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 4,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Session,
            description = "Transforma profundamente um objeto, criatura mortal ou terreno em outra expressão do seu Domínio (aço em vidro, chuva em cinzas, memória em pedra); alvos relevantes testam CD 15 + Domínio.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.milagre_mitico",
            name = "Milagre Mítico Regional",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Reescreve o Domínio em escala de cidade ou província: faz o sol nascer à meia-noite, ergue uma cidadela viva, extingue uma praga inteira ou transforma o destino de um vale.",
        ),
        DivineDomainActPreset(
            id = "act.dominio.apagamento",
            name = "Palavra de Apagamento",
            pillar = DivinePillarKind.DOMINIO,
            costPd = 7,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Ato supremo exclusivo de Deus Maior: apaga permanentemente da existência um alvo vulnerável, memória coletiva, linhagem ou Deus Menor derrotado sob o peso absoluto do Domínio.",
        ),

        // --- SANTUARIO (7) ---
        DivineDomainActPreset(
            id = "act.santuario.sinal_limiar",
            name = "Convite de Limiar",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Personal,
            durationKind = DurationKind.Instant,
            description = "Concede ou revoga na hora o direito de passagem de um alvo no seu Santuário, ou acende um guia luminoso/sonoro conduzindo convidados pelo caminho seguro até sua presença.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.remodelar_chancel",
            name = "Arquitetura Viva",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 1,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Session,
            description = "Remodela salões, clima, luz, distâncias ou labirintos dentro do próprio Santuário em um gesto, isolando invasores ou aproximando aliados em segundos.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.abrigo_consagrado",
            name = "Projeção da Lei do Santuário",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Impõe temporariamente uma lei do seu Santuário sobre a cena atual em Nulvara (paz forçada, verdade obrigatória, abrigo climático ou imunidade contra emboscadas mortais).",
        ),
        DivineDomainActPreset(
            id = "act.santuario.prisao_labirinto",
            name = "Fronteira Inescapável",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Dobra o espaço ao redor de um invasor dentro do Santuário ou de um limiar consagrado, fazendo toda saída levá-lo de volta ao centro até que você libere (CD 15 + Santuário).",
        ),
        DivineDomainActPreset(
            id = "act.santuario.banimento_limiar",
            name = "Expulsão Soberana",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 3,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Instant,
            description = "Quando alguém viola seu Santuário ou agride um protegido, arranca o invasor para fora das fronteiras consagradas ou para um ponto distante seguro (CD 15 + Santuário).",
        ),
        DivineDomainActPreset(
            id = "act.santuario.portal_sagrado",
            name = "Portal de Mundos",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 4,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Scene,
            description = "Milagre de Gating: rasga uma passagem estável entre o local atual, o coração do seu Santuário ou outro limiar ligado ao seu Domínio para você e aliados voluntários.",
        ),
        DivineDomainActPreset(
            id = "act.santuario.santuario_movel",
            name = "Coroação do Terreno",
            pillar = DivinePillarKind.SANTUARIO,
            costPd = 5,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Long,
            durationKind = DurationKind.Session,
            description = "Consagra um distrito, fortaleza ou campo de batalha inteiro como extensão temporária do seu Santuário, concedendo supremacia defensiva e todas as suas leis locais.",
        ),

        // --- PRESENCA (7) ---
        DivineDomainActPreset(
            id = "act.presenca.sussurro_ancora",
            name = "Sinal de Presságio",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 0,
            executionKind = ExecutionKind.Free,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Envia deliberadamente uma frase curta, presságio simbólico ou calafrio de aviso diretamente à mente de um Arauto ou fiel vinculado, a qualquer distância.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.bencao_vinculo",
            name = "Investidura de Presença",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 1,
            executionKind = ExecutionKind.Reaction,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Canaliza sua essência através de um Arauto ou Âncora para conceder proteção decisiva, coragem inabalável ou sucesso milagroso em um teste crítico.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.chamado_do_conceito",
            name = "Convocar Vínculo",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Undefined,
            durationKind = DurationKind.Instant,
            description = "Puxa instantaneamente uma Âncora, relíquia consagrada ou Arauto voluntário até a sua presença pelo fio espiritual, ignorando qualquer distância mundana.",
        ),
        DivineDomainActPreset(
            id = "act.presenca.pacto_vinculante",
            name = "Selar Juramento Vivo",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 2,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Short,
            durationKind = DurationKind.Session,
            description = "Consagra um acordo voluntário entre presentes: quem cumprir o pacto recebe favor do seu Domínio; quem traí-lo sofre marca conceitual e peso espiritual imediato (CD 15 + Presença).",
        ),
        DivineDomainActPreset(
            id = "act.presenca.epifania_avassaladora",
            name = "Epifania Terrível ou Gloriosa",
            pillar = DivinePillarKind.PRESENCA,
            costPd = 3,
            executionKind = ExecutionKind.Action,
            rangeBand = RangeBand.Medium,
            durationKind = DurationKind.Scene,
            description = "Revela sua grandeza divina sem filtros: dobra joelhos, quebra formações inimigas ou silencia um conflito inteiro sob o peso da sua autoridade (CD 15 + Presença).",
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

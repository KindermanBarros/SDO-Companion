package com.kinderman.sdo.presentation.character

import com.kinderman.sdo.ui.SdoInfoItem

/** Structured `(i)` help content shared by Inventory, Body, and Item Creation surfaces. */
internal object EquipmentInfoGuide {
    const val INVENTORY_INFO_TITLE = "Sistema de Equipamentos"
    const val INVENTORY_INFO_SUMMARY =
        "Inventário e Corpo são duas visões do mesmo sistema: vestir ou empunhar em uma aba atualiza a outra automaticamente."

    val inventoryItems: List<SdoInfoItem> = listOf(
        SdoInfoItem(
            badge = "ALOCAÇÃO",
            title = "Guardado · Mochila · Acesso Rápido",
            body = "Guardado fica fora da Carga. Mochila exige um Recipiente vestido e soma Carga sem ativar efeitos. Acesso Rápido comporta até 2 itens de Carga ≤ 1 prontos para saque.",
        ),
        SdoInfoItem(
            badge = "CORPO",
            title = "Vestido vs. Empunhado",
            body = "Vestido vincula o item às regiões corporais (ativando PG, PL regional, LA e capacidade de Mochila). Empunhado ocupa Mão esquerda, Mão direita ou Ambas as mãos (ativando Ataque, Dano e PG de Escudo). Vestir luvas/manoplas não impede empunhar armas.",
        ),
        SdoInfoItem(
            badge = "ESCUDOS",
            title = "Nas costas vs. Empunhado",
            body = "Escudos podem ficar presos nas costas (Torso) sem ocupar as mãos, mas só concedem sua PG enquanto estiverem empunhados em uma mão.",
        ),
        SdoInfoItem(
            badge = "CONDIÇÃO",
            title = "Durabilidade · Sucata · Quebrado",
            body = "Durabilidade 0 torna o item Sucata (armas têm desvantagem e −1 categoria de dado; armaduras reduzem PG/PL pela metade). Novo dano em Sucata quebra o item e remove seus efeitos.",
        ),
        SdoInfoItem(
            badge = "CARGA",
            title = "Capacidade e Sobrecarga",
            body = "Carga máxima = 2 + FOR + Recipiente equipado. Acima do limite: Sobrecarregado (−5 m, −2 Esquiva, desvantagem física). Com +4 ou mais de excesso: Imóvel.",
        ),
    )

    const val BODY_INFO_TITLE = "Corpo, Regiões e Mãos"
    const val BODY_INFO_SUMMARY =
        "Acompanha as 10 regiões corporais (tabela d10), falhas/lesões, itens vestidos e o que está empunhado em cada mão."

    val bodyItems: List<SdoInfoItem> = listOf(
        SdoInfoItem(
            badge = "REGRAS D10",
            title = "Integridade e Falhas (0 a 4)",
            body = "Cada região vai de Intacta (0 falhas) a Danificada (1–3) e Destruída (4 falhas). O Ajuste de PL soma-se à PL dos itens vestidos naquela região.",
        ),
        SdoInfoItem(
            badge = "SLOTS",
            title = "Exclusividade por Região",
            body = "Cada região comporta até 1 Armadura e 1 Acessório vestidos simultaneamente. Escudos nas costas e Recipientes no Torso não bloqueiam sua armadura ou acessório.",
        ),
        SdoInfoItem(
            badge = "MÃOS",
            title = "Mão Esquerda e Mão Direita",
            body = "Mão esquerda e Mão direita diferenciam o que está Vestido (ex.: manoplas) do que está Empunhado (armas de 1 ou 2 mãos e escudos ativos).",
        ),
    )

    const val ITEM_CREATOR_INFO_TITLE = "Criação e Edição de Itens"
    const val ITEM_CREATOR_INFO_SUMMARY =
        "Use a Forja SDO para montar equipamentos pelas tabelas oficiais ou crie/edite qualquer item livremente do zero."

    val itemCreatorItems: List<SdoInfoItem> = listOf(
        SdoInfoItem(
            badge = "FORJA SDO",
            title = "Base · Material/Liga · Qualidade",
            body = "Calcula automaticamente PH, preço, carga, durabilidade, PG, PL, LA e espaços de aprimoramento segundo o Livro do Jogador.",
        ),
        SdoInfoItem(
            badge = "DO ZERO",
            title = "Personalização Completa",
            body = "Escolha a categoria para exibir apenas os campos relevantes: múltiplas regiões corporais, empunhadura (1 ou 2 mãos), PG/PL/LA, Ataque/Dano/Alcance, capacidade de mochila e efeitos extras.",
        ),
        SdoInfoItem(
            badge = "EDIÇÃO",
            title = "Reeditável a qualquer momento",
            body = "Todo item do inventário pode ser reaberto para ajustar regiões, proteções, mãos, durabilidade e efeitos mantendo a sincronização com o Corpo.",
        ),
    )
}

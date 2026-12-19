package com.kinderman.sdo.domain.model

val Ability.allowsMechanicalEditing: Boolean
    get() = definition == null && source?.kind != SourceKind.Race

/** Edits custom mechanics without treating favorite or availability as part of the replacement. */
fun Character.withUpdatedCanonicalAbility(replacement: Ability): Character =
    mutateCanonicalAbility(replacement.id) { current ->
        if (!current.allowsMechanicalEditing) return@mutateCanonicalAbility current
        val updated = replacement.copy(
            favorite = current.favorite,
            available = current.available,
            revision = current.revision,
        )
        if (updated == current) current else updated.copy(revision = current.revision + 1)
    }

fun Character.withCanonicalAbilityFavoriteToggled(id: String): Character =
    mutateCanonicalAbility(id) { it.copy(favorite = !it.favorite) }

private fun Character.mutateCanonicalAbility(id: String, transform: (Ability) -> Ability): Character {
    val canonical = allCanonicalAbilitiesSafely()
    val index = canonical.indexOfFirst { it.id == id }
    if (index < 0) return this
    val current = canonical[index]
    val updated = transform(current)
    if (updated == current) return this
    val updatedAbilities = canonical.mapIndexed { position, ability ->
        if (position == index) updated else ability
    }
    return copy(abilities = updatedAbilities)
}

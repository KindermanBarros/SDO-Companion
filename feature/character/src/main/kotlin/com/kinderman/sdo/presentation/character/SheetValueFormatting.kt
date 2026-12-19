package com.kinderman.sdo.presentation.character

internal fun Int.signed(): String = if (this >= 0) "+$this" else toString()

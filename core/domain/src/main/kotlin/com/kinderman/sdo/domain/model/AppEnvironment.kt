package com.kinderman.sdo.domain.model

/** Build-time environment flags injected from `:app` into `:core:data` and `:feature:*`. */
data class AppEnvironment(
    val isDev: Boolean,
)

package com.kinderman.sdo.domain.model

import kotlinx.coroutines.CoroutineDispatcher

/**
 * Injectable coroutine dispatchers so repositories, ViewModels, and UI helpers avoid
 * hardcoded `Dispatchers.*` references and remain deterministically testable.
 */
data class AppDispatchers(
    val io: CoroutineDispatcher,
    val default: CoroutineDispatcher,
)

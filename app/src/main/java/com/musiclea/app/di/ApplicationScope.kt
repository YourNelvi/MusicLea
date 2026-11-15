package com.musiclea.app.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The scope that owns work which must outlive the screen that asked for it.
 *
 * A download keeps running when the user leaves the tab, so it cannot live in a view model.
 */
class ApplicationScope(
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
)

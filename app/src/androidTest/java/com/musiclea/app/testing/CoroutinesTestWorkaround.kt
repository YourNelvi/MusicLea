package com.musiclea.app.testing

import kotlinx.coroutines.CoroutineExceptionHandler

private const val COLLECTOR = "kotlinx.coroutines.test.internal.ExceptionCollectorAsService"

/**
 * Lets `runTest` start on an Android 16 device.
 *
 * The library keeps the handlers its `ServiceLoader` found in a list built once, by the classloader
 * that loads `kotlinx-coroutines-core` — the app's. Android 16 no longer lets that loader see the
 * test APK's `META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler`, which is the only
 * place the test collector is declared, so the check inside `TestScopeImpl.enter` fails and every
 * Compose test dies before its body.
 *
 * The list is `Collections.unmodifiableList`, so the field is replaced with a copy that includes
 * the collector. Identity is not a problem: `ExceptionCollector.equals` accepts the service twin.
 * On a device where the lookup already works this returns without touching anything.
 *
 * Upstream: https://github.com/Kotlin/kotlinx.coroutines/issues/4782
 */
fun seedCoroutinesTestExceptionCollector() {
    val holder = Class.forName("kotlinx.coroutines.internal.CoroutineExceptionHandlerImplKt")
    val field = holder.getDeclaredField("platformExceptionHandlers")
    field.isAccessible = true

    @Suppress("UNCHECKED_CAST")
    val current = field.get(null) as Collection<CoroutineExceptionHandler>
    if (current.any { it.javaClass.name == COLLECTOR }) return

    val collector = Class.forName(COLLECTOR)
        .getDeclaredConstructor()
        .newInstance() as CoroutineExceptionHandler
    field.set(null, ArrayList(current).apply { add(collector) })
}

package com.musiclea.app.testing

import kotlinx.coroutines.CoroutineExceptionHandler

private const val COLLECTOR = "kotlinx.coroutines.test.internal.ExceptionCollectorAsService"

/**
 * Lets `runTest` start on a device whose class loader hides the test services.
 *
 * The library keeps the handlers its `ServiceLoader` found in a collection built once, by the
 * classloader that loads `kotlinx-coroutines-core` — the app's. That loader cannot see the test
 * APK's `META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler`, which is the only place
 * the test collector is declared, so the check inside `TestScopeImpl.enter` fails and every
 * Compose test dies before its body.
 *
 * The collection is extended in place. Android 17 refuses to write a private static final field,
 * so replacing it with a copy is not an option; the library only asks whether the collection
 * contains the collector, which an in-place addition satisfies. The debug APK declares a second
 * handler, so the library materializes an `ArrayList` instead of an immutable one-element list.
 * Identity is not a problem: `ExceptionCollector.equals` accepts the service twin. On a device
 * where the lookup already works this returns without touching anything.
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
    try {
        @Suppress("UNCHECKED_CAST")
        (current as MutableCollection<CoroutineExceptionHandler>).add(collector)
    } catch (error: UnsupportedOperationException) {
        throw IllegalStateException(
            "The platform handler list is immutable; the debug APK must declare a second " +
                "CoroutineExceptionHandler so the library materializes a writable list",
            error,
        )
    }
}

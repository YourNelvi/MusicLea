package com.musiclea.app.debug

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Keeps the platform handler list writable in debug builds.
 *
 * `kotlinx-coroutines-core` collects its service handlers with `Sequence.toList()`, which returns
 * an immutable one-element list when the Android pre-handler is the only entry. The instrumented
 * tests append their collector to that list, and Android 17 refuses to replace the static field
 * that holds it. A second declared handler makes the library materialize an `ArrayList`, which the
 * test can extend. Handling nothing is the point: only the list's mutability is needed.
 */
internal class NoopCoroutineExceptionHandler :
    AbstractCoroutineContextElement(CoroutineExceptionHandler), CoroutineExceptionHandler {

    override fun handleException(context: CoroutineContext, exception: Throwable) = Unit
}

package com.onetouch.translator.offline

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lightweight suspending bridge for Google Play Services / ML Kit [Task] APIs.
 */
internal suspend fun <T> Task<T>.awaitTask(): T {
    if (isComplete) {
        val ex = exception
        return when {
            ex != null -> throw ex
            isCanceled -> throw CancellationException("Task was cancelled.")
            else -> result
        }
    }

    return suspendCancellableCoroutine { cont ->
        addOnSuccessListener { value ->
            if (cont.isActive) {
                cont.resume(value)
            }
        }
        addOnFailureListener { error ->
            if (cont.isActive) {
                cont.resumeWithException(error)
            }
        }
        addOnCanceledListener {
            if (cont.isActive) {
                cont.cancel()
            }
        }
    }
}

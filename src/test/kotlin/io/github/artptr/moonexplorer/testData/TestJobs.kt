package io.github.artptr.moonexplorer.testData

import com.intellij.testFramework.PlatformTestUtil
import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicReference

/**
 * Dispatches the events of the EDT until this job completes. [name] tells what the job does, for example "The action".
 * If the job fails, the test fails with the exception of the job. If the job does not complete in 10 seconds, the test fails.
 * Call this function on the EDT. Use it for a coroutine that needs the EDT before it completes.
 */
fun Job.awaitDispatching(name: String) {
    val failure = AtomicReference<Throwable?>()
    invokeOnCompletion(failure::set)
    PlatformTestUtil.waitWithEventsDispatching("$name did not complete", { isCompleted }, 10)
    failure.get()?.let { throw AssertionError("$name failed", it) }
}

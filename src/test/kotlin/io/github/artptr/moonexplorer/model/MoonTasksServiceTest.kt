package io.github.artptr.moonexplorer.model

import com.intellij.openapi.components.service
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.util.io.FileUtil
import io.github.artptr.moonexplorer.cli.CliResult
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.settings.MoonExecutableService
import io.github.artptr.moonexplorer.settings.MoonLocation
import io.github.artptr.moonexplorer.settings.MoonSettings
import io.github.artptr.moonexplorer.testData.TestData
import io.github.artptr.moonexplorer.testData.fakeMoonExecutable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

class MoonTasksServiceTest : MoonTasksServiceTestCase() {

    private val recorded = TestData.recorded("query-projects.json")

    private val loaded get() = TestData.recordedState()

    private val executables get() = project.service<MoonExecutableService>()

    private val location get() = MoonLocation(TestData.workspaceRoot, TEST_MOON, "")

    fun testDefaultQueryRunsMoonQueryProjects() {
        // The fake moon is a shell script. Thus this test does not run on Windows.
        if (SystemInfo.isWindows) return
        // The script writes one project. The ID of the project is the first two arguments.
        // For the task graph, the script writes one task. The target of the task is the first two arguments.
        val moon = fakeMoonExecutable(
            content = $$"""
                #!/bin/sh
                if [ "$1" = task-graph ]; then
                  printf '{"data": {"0": {"target": "%s-%s", "deps": [{"target": "a:b"}]}}}' "$1" "$2"
                else
                  printf '{"projects": [{"id": "%s-%s", "tasks": {"t": {"id": "t"}}}]}' "$1" "$2"
                fi

            """.trimIndent(),
        )
        project.service<MoonSettings>().executablePath = moon.toString()
        // Use the default query, not the fake from setUp.
        resetWithTimeout { service.resetForTests() }
        service.executables.projectDirProvider = { TestData.workspace.toPath() }
        service.refresh()
        val expected = MoonProject("query-projects", listOf(MoonTask("t", "query-projects:t", null)))
        val graph = TaskGraph(mapOf("a:b" to setOf("task-graph---json")))
        service.awaitState(TestData.loadedState(WorkspaceTasks(listOf(expected)), taskGraph = graph))
    }

    fun testServiceShowsTheTasksBeforeTheTaskGraphCompletes() {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        service.taskGraph = {
            started.complete(Unit)
            finish.await()
            CliResult.Success(TestData.recorded("task-graph.json"))
        }
        service.refresh()
        service.awaitState(TestData.loadedState(TestData.recordedTasks(), taskGraph = null))
        started.awaitWithTimeout()
        finish.complete(Unit)
        service.awaitState(loaded)
    }

    fun testRefreshKeepsTheLastTaskGraphUntilTheCommandCompletes() {
        service.loadRecorded()
        val last = service.state.value
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        service.taskGraph = {
            started.complete(Unit)
            finish.await()
            CliResult.Success("""{"data": {}}""")
        }
        service.refresh()
        started.awaitWithTimeout()
        // The result of moon query projects did not change. Thus the state is the same instance, with the last task graph.
        service.awaitState(last)
        assertSame(last, service.state.value)
        finish.complete(Unit)
        service.awaitState(TestData.loadedState(TestData.recordedTasks(), taskGraph = TaskGraph()))
    }

    fun testTwoMoonProcessesRunAtTheSameTime() {
        // Each command waits until the other command starts. If the commands run one after the other, the load does not complete.
        val queryStarted = CompletableDeferred<Unit>()
        val graphStarted = CompletableDeferred<Unit>()
        service.queryProjects = {
            queryStarted.complete(Unit)
            graphStarted.await()
            CliResult.Success(recorded)
        }
        service.taskGraph = {
            graphStarted.complete(Unit)
            queryStarted.await()
            CliResult.Success(TestData.recorded("task-graph.json"))
        }
        service.refresh()
        service.awaitState(loaded)
    }

    fun testQueryFailureCancelsTheTaskGraph() {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        service.taskGraph = {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        service.queryProjects = {
            started.await()
            CliResult.Failed("bad config")
        }
        service.refresh()
        service.awaitState(TasksState.MoonFailed(MoonFailure.Error("bad config")))
        cancelled.awaitWithTimeout()
    }

    fun testTaskGraphFailureRemovesOnlyTheTaskGraph() {
        service.loadRecorded()
        service.taskGraph = { CliResult.Failed("moon cannot make the graph") }
        service.refresh()
        service.awaitState(TestData.loadedState(TestData.recordedTasks(), taskGraph = null))
    }

    fun testNewLoadCancelsTheTaskGraphOfTheLastLoad() {
        val started = CompletableDeferred<Unit>()
        service.taskGraph = {
            started.complete(Unit)
            awaitCancellation()
        }
        service.refresh()
        started.awaitWithTimeout()
        service.taskGraph = { CliResult.Success(TestData.recorded("task-graph.json")) }
        service.refresh()
        service.awaitState(loaded)
    }

    fun testTimeoutComesFromTheSettings() {
        project.service<MoonSettings>().timeoutSeconds = 90
        assertEquals(90_000, service.timeoutMillis())
    }

    fun testDefaultQueryStopsMoonAfterTheTimeLimitFromTheSettings() {
        // The fake moon is a shell script. Thus this test does not run on Windows.
        if (SystemInfo.isWindows) return
        // The script does not stop before the time limit. `exec` replaces the shell. Thus the plugin stops the `sleep` process.
        val moon = fakeMoonExecutable(content = "#!/bin/sh\nexec sleep 30\n")
        val settings = project.service<MoonSettings>()
        settings.executablePath = moon.toString()
        settings.timeoutSeconds = 1
        // Use the default query, not the fake from setUp.
        resetWithTimeout { service.resetForTests() }
        service.executables.projectDirProvider = { TestData.workspace.toPath() }
        service.refresh()
        service.awaitState(TasksState.MoonFailed(MoonFailure.TimedOut))
    }

    fun testRefreshAfterALoadKeepsTheLastLoad() {
        service.loadRecorded()
        val state = service.startEndlessRefresh()
        assertEquals(TasksState.Loading(loaded), state)
        assertEquals(TestData.recordedTasks(), state.loadedTasks)
    }

    fun testRefreshAfterAFailedRefreshKeepsTheLastLoad() {
        val stale = service.loadStale()
        assertEquals(TasksState.Loading(stale.last, stale.failure), service.startEndlessRefresh())
    }

    fun testSecondRefreshDuringALoadKeepsTheFailure() {
        val stale = service.loadStale()
        service.startEndlessRefresh()
        assertEquals(TasksState.Loading(stale.last, stale.failure), service.startEndlessRefresh())
    }

    fun testRefreshAfterAFailureWithoutAnEarlierLoadHasNoFailure() {
        service.loadFailed("bad config")
        // refresh sets the Loading state before it returns.
        assertEquals(TasksState.Loading(null), service.startEndlessRefresh())
    }

    fun testRefreshAfterNoWorkspaceDoesNotKeepTheOldTasks() {
        service.loadRecorded()
        service.loadNoWorkspace()
        service.executables.projectDirProvider = { TestData.workspace.toPath() }
        assertEquals(TasksState.Loading(null), service.startEndlessRefresh())
    }

    fun testResetWithTimeoutFailsIfAJobDoesNotStop() {
        val release = CompletableDeferred<Unit>()
        try {
            val error = runCatching { resetWithTimeout(100.milliseconds) { withContext(NonCancellable) { release.await() } } }.exceptionOrNull()
            assertInstanceOf(error, AssertionError::class.java)
            assertTrue(error!!.message!!.startsWith("The reset did not complete"))
        } finally {
            release.complete(Unit)
        }
    }

    fun testRefreshUsesTheInputsOfTheCall() {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        service.queryProjects = {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                // Keep the first load active after the cancel. Thus the second load waits for it.
                withContext(NonCancellable) { release.await() }
            }
        }
        try {
            service.refresh()
            started.awaitWithTimeout()
            service.queryProjects = { CliResult.Failed("second refresh") }
            service.refresh()
            // A change after the call must not go into the load of the call.
            service.queryProjects = { CliResult.Failed("later change") }
            release.complete(Unit)
            service.awaitState(TasksState.MoonFailed(MoonFailure.Error("second refresh")))
        } finally {
            // If the test fails before this step, tearDown must not wait for the first load without end.
            release.complete(Unit)
        }
    }

    fun testRefreshCancelsThePreviousLoad() {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        service.queryProjects = {
            if (calls.incrementAndGet() == 1) {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            } else {
                CliResult.Success(recorded)
            }
        }
        service.refresh()
        started.awaitWithTimeout()
        service.refresh()
        service.awaitState(loaded)
        assertTrue("The first load must be cancelled", cancelled.isCompleted)
        assertEquals(2, calls.get())
    }

    fun testStartupActivityLoadsTheTasks() {
        service.queryProjects = { CliResult.Failed("from startup") }
        runBlocking { MoonTasksStartupActivity().execute(project) }
        service.awaitState(TasksState.MoonFailed(MoonFailure.Error("from startup")))
    }

    fun testFailureAfterASuccessfulLoadGivesStaleAndASuccessGivesLoaded() {
        service.loadStale("bad config")
        service.queryProjects = { CliResult.Success(recorded) }
        service.refresh()
        service.awaitState(loaded)
    }

    fun testRefreshWithTheSameResultKeepsTheLoadedInstance() {
        service.loadRecorded()
        val first = service.state.value
        // refresh sets the Loading state before it returns. Thus awaitState waits for the result of the new load.
        service.refresh()
        service.awaitState(loaded)
        assertSame(first, service.state.value)
    }

    fun testLoadTrackerChangesOnlyWhenTheLastLoadChanges() {
        service.loadRecorded()
        val count = service.loadTracker.modificationCount
        // The Loading state keeps the last load, and a load with the same result keeps the instance. Thus the tracker does not change.
        service.refresh()
        service.awaitState(loaded)
        assertEquals(count, service.loadTracker.modificationCount)
        service.taskGraph = { CliResult.Failed("moon cannot make the graph") }
        service.refresh()
        service.awaitState(TestData.loadedState(TestData.recordedTasks(), taskGraph = null))
        assertTrue(service.loadTracker.modificationCount > count)
    }

    fun testNoWorkspaceRemovesTheLastSuccessfulLoad() {
        service.loadRecorded()
        val empty = FileUtil.createTempDirectory("no-workspace", null, true).toPath()
        service.executables.projectDirProvider = { empty }
        service.refresh()
        service.awaitState(TasksState.NoWorkspace)
        assertNull(service.configWatch.root)
        assertEmpty(service.configWatch.sources)
        // A failure after the next refresh is not stale.
        service.executables.projectDirProvider = { TestData.workspace.toPath() }
        service.loadFailed("bad config")
    }

    fun testLoadSetsTheConfigWatch() {
        service.loadRecorded()
        assertEquals(TestData.workspaceRoot, service.configWatch.root)
        assertEquals(TestData.recordedTasks().sources, service.configWatch.sources)
        // A failure keeps the sources of the last successful load.
        service.queryProjects = { CliResult.Failed("bad config") }
        service.refresh()
        service.awaitState(TasksState.Stale(loaded, TasksState.MoonFailed(MoonFailure.Error("bad config"))))
        assertEquals(TestData.recordedTasks().sources, service.configWatch.sources)
    }

    fun testConfigWatchKeepsTheSourcesDuringARefresh() {
        service.loadRecorded()
        service.startEndlessRefresh()
        assertEquals(TestData.workspaceRoot, service.configWatch.root)
        assertEquals(TestData.recordedTasks().sources, service.configWatch.sources)
    }

    fun testConfigWatchHasTheRootDuringTheFirstLoad() {
        service.startEndlessRefresh()
        // A change during the first load must cause a refresh. Thus the listener must know the root before moon completes.
        assertEquals(TestData.workspaceRoot, service.configWatch.root)
    }

    fun testManyScheduledRefreshesCauseOneQuery() {
        val calls = AtomicInteger()
        service.queryProjects = {
            calls.incrementAndGet()
            CliResult.Success(recorded)
        }
        // The time between the calls is much shorter than the delay. Thus a slow computer does not cause a second query.
        service.refreshDelay = 300.milliseconds
        repeat(10) { service.scheduleRefresh() }
        service.awaitState(loaded)
        // Wait longer than the delay. No other refresh must start.
        Thread.sleep(600)
        assertEquals(1, calls.get())
    }

    fun testScheduledRefreshWaitsForTheDelay() {
        val calls = AtomicInteger()
        service.queryProjects = {
            calls.incrementAndGet()
            CliResult.Success(recorded)
        }
        // The delay is 10 times the sleep. Thus a slow computer does not start the refresh before the check.
        service.refreshDelay = 1_000.milliseconds
        service.scheduleRefresh()
        Thread.sleep(100)
        assertEquals(0, calls.get())
        service.awaitState(loaded)
        assertEquals(1, calls.get())
    }

    fun testManualRefreshCancelsTheScheduledRefresh() {
        val calls = AtomicInteger()
        service.queryProjects = {
            calls.incrementAndGet()
            CliResult.Success(recorded)
        }
        service.refreshDelay = 200.milliseconds
        service.scheduleRefresh()
        service.refresh()
        service.awaitState(loaded)
        // Wait longer than the delay. The cancelled refresh must not start.
        Thread.sleep(600)
        assertEquals(1, calls.get())
    }

    fun testLoadFindsMoonOneTimeForTheTwoCommands() {
        val searches = AtomicInteger()
        val used = CopyOnWriteArrayList<MoonLocation>()
        service.executables.search = { _, _ ->
            searches.incrementAndGet()
            MoonExecutableSearch(TEST_MOON, emptyList())
        }
        service.queryProjects = {
            used.add(it)
            CliResult.Success(recorded)
        }
        service.taskGraph = {
            used.add(it)
            CliResult.Success(TestData.recorded("task-graph.json"))
        }
        service.loadRecorded()
        assertEquals(1, searches.get())
        assertEquals(listOf(location, location), used.toList())
    }

    fun testLoadWithoutMoonGivesNotFoundAndRunsNoCommand() {
        val examined = listOf(Path.of("/a/moon"))
        val calls = AtomicInteger()
        service.executables.search = { _, _ -> MoonExecutableSearch(null, examined) }
        service.queryProjects = {
            calls.incrementAndGet()
            CliResult.Success(recorded)
        }
        service.taskGraph = {
            calls.incrementAndGet()
            CliResult.Success("{}")
        }
        service.refresh()
        service.awaitState(TasksState.MoonFailed(MoonFailure.NotFound(examined)))
        assertEquals(0, calls.get())
    }

    fun testLoadFindsMoonWithThePathFromTheSettings() {
        project.service<MoonSettings>().executablePath = "bin/moon"
        val paths = CopyOnWriteArrayList<String>()
        service.executables.search = { path, _ ->
            paths.add(path)
            MoonExecutableSearch(TEST_MOON, emptyList())
        }
        service.loadRecorded()
        assertEquals(listOf("bin/moon"), paths.toList())
        assertEquals(location.copy(settingsPath = "bin/moon"), executables.lastSuccessfulLoad())
    }

    fun testNoLoadGivesNoLocation() {
        assertNull(executables.lastSuccessfulLoad())
    }

    fun testSuccessfulLoadSetsTheLocation() {
        service.loadRecorded()
        assertEquals(location, executables.lastSuccessfulLoad())
    }

    fun testFailedRefreshKeepsTheLocationOfTheLastLoad() {
        service.loadStale()
        assertEquals(location, executables.lastSuccessfulLoad())
    }

    fun testNoWorkspaceRemovesTheLocation() {
        service.loadRecorded()
        service.loadNoWorkspace()
        assertNull(executables.lastSuccessfulLoad())
    }

    fun testChangeOfThePathInTheSettingsHidesTheLocation() {
        service.loadRecorded()
        val settings = project.service<MoonSettings>()
        settings.executablePath = "bin/moon"
        assertNull(executables.lastSuccessfulLoad())
        // The service keeps the location. The location agrees with the settings again, thus the service gives it.
        settings.executablePath = ""
        assertEquals(location, executables.lastSuccessfulLoad())
    }

    fun testExecutableForTheRootOfTheLastLoadIsTheExecutableOfTheLoad() {
        service.loadRecorded()
        executables.search = { _, _ -> throw AssertionError("The service must not find moon again") }
        assertEquals(MoonExecutableSearch(TEST_MOON, emptyList()), executables.executableFor(TestData.workspaceRoot))
    }

    fun testExecutableForADifferentRootFindsMoonAgain() {
        service.loadRecorded()
        val other = TestData.workspaceRoot.resolve("apps")
        val found = MoonExecutableSearch(Path.of("/other/moon"), emptyList())
        val roots = CopyOnWriteArrayList<Path?>()
        executables.search = { _, root ->
            roots.add(root)
            found
        }
        assertEquals(found, executables.executableFor(other))
        assertEquals(listOf<Path?>(other), roots.toList())
    }

    fun testExecutableForAfterAChangeOfThePathInTheSettingsFindsMoonWithTheNewPath() {
        service.loadRecorded()
        project.service<MoonSettings>().executablePath = "bin/moon"
        val found = MoonExecutableSearch(Path.of("/new/moon"), emptyList())
        val searches = CopyOnWriteArrayList<Pair<String, Path?>>()
        executables.search = { path, root ->
            searches.add(path to root)
            found
        }
        assertEquals(found, executables.executableFor(TestData.workspaceRoot))
        assertEquals(listOf("bin/moon" to TestData.workspaceRoot), searches.toList())
    }

    fun testRunMoonUsesTheExecutableOfTheLastLoad() {
        service.loadRecorded()
        executables.search = { _, _ -> throw AssertionError("The service must not find moon again") }
        val result = runBlocking {
            service.runMoon(TestData.workspaceRoot) { executable, root, _ -> CliResult.Success("$executable|$root") }
        }
        assertEquals(CliResult.Success("$TEST_MOON|${TestData.workspaceRoot}"), result)
    }

    fun testErrorOfTheSearchGivesUnexpectedError() {
        service.executables.search = { _, _ -> throw IllegalStateException("search failed") }
        service.refresh()
        service.awaitState(TasksState.UnexpectedError)
    }

    fun testErrorOfTheSearchAfterALoadGivesStaleAndKeepsTheLocation() {
        service.loadRecorded()
        service.executables.search = { _, _ -> throw IllegalStateException("search failed") }
        service.refresh()
        service.awaitState(TasksState.Stale(loaded, TasksState.UnexpectedError))
        assertEquals(location, executables.lastSuccessfulLoad())
    }
}

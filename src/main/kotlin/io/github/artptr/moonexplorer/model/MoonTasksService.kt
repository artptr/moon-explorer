package io.github.artptr.moonexplorer.model

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.ModificationTracker
import com.intellij.openapi.util.SimpleModificationTracker
import io.github.artptr.moonexplorer.cli.CliResult
import io.github.artptr.moonexplorer.cli.MoonCli
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.settings.MoonExecutableService
import io.github.artptr.moonexplorer.settings.MoonLocation
import io.github.artptr.moonexplorer.settings.MoonSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.annotations.TestOnly
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the tasks of the moon workspace for the IDE project.
 * [project] is the IDE project of the service. [scope] is the coroutine scope of the service. The tool window uses it to collect [state].
 */
@Service(Service.Level.PROJECT)
class MoonTasksService(internal val project: Project, val scope: CoroutineScope) {

    private val _state = MutableStateFlow<TasksState>(TasksState.Loading(null))

    /** The current state. The tool window shows this state. */
    val state: StateFlow<TasksState> = _state.asStateFlow()

    private val _loadTracker = SimpleModificationTracker()

    /**
     * Changes when the last successful load of [state] changes. The cached values of the configuration files use it as a dependency.
     * The tracker changes after the state changes. Thus a cached value can contain the old load. Refer to [io.github.artptr.moonexplorer.config.configInsights].
     */
    val loadTracker: ModificationTracker get() = _loadTracker

    /** Sets the state. If the last successful load changes, the function also changes [loadTracker]. */
    private fun setState(state: TasksState) {
        val old = _state.value
        _state.value = state
        if (state.lastLoaded !== old.lastLoaded) _loadTracker.incModificationCount()
    }

    private var job: Job? = null

    /** The refresh that [scheduleRefresh] started. It waits for [refreshDelay]. The value is null if no refresh waits. */
    private var pending: Job? = null

    /** The data of the last load for [MoonConfigFileListener]. */
    @Volatile
    internal var configWatch: ConfigWatch = ConfigWatch(null, null)
        private set

    private val defaultProjectDir: () -> Path? = { project.service<MoonExecutableService>().projectDir() }
    private val defaultFindExecutable: (String, Path) -> MoonExecutableSearch = { settingsPath, root ->
        project.service<MoonExecutableService>().search(settingsPath, root)
    }
    private val defaultQueryProjects: suspend (MoonLocation) -> CliResult = ::queryProjects
    private val defaultTaskGraph: suspend (MoonLocation) -> CliResult = ::taskGraph

    /**
     * Gives the IDE project directory. Tests change this value.
     * Change it only on the test thread, before you call [refresh]. Each load uses the value from its call.
     */
    internal var projectDir: () -> Path? = defaultProjectDir

    /**
     * Finds moon with the path from the settings (the first argument) in the workspace root (the second argument).
     * Each load with a workspace calls it one time. Tests change this value to a fake.
     * Change it only on the test thread, before you call [refresh]. Each load uses the value from its call.
     */
    internal var findExecutable: (String, Path) -> MoonExecutableSearch = defaultFindExecutable

    /**
     * Runs `moon query projects` with the workspace root and the executable of the load. Tests change this value to a fake.
     * Change it only on the test thread, before you call [refresh]. Each load uses the value from its call.
     */
    internal var queryProjects: suspend (MoonLocation) -> CliResult = defaultQueryProjects

    /**
     * Runs `moon task-graph --json` with the workspace root and the executable of the load. Tests change this value to a fake.
     * Change it only on the test thread, before you call [refresh]. Each load uses the value from its call.
     */
    internal var taskGraph: suspend (MoonLocation) -> CliResult = defaultTaskGraph

    /**
     * The time that [scheduleRefresh] waits before the refresh. Tests change this value.
     * Change it only on the test thread, before you call [scheduleRefresh].
     */
    internal var refreshDelay: Duration = REFRESH_DELAY

    /**
     * Refreshes the tasks after [refreshDelay]. If the function gets a new call in this time, it starts to wait again.
     * Thus many changes in a short time cause only one load.
     */
    @Synchronized
    fun scheduleRefresh() {
        pending?.cancel()
        val wait = refreshDelay
        pending = scope.launch {
            delay(wait)
            synchronized(this@MoonTasksService) {
                // A new call can cancel this job after the delay. Then the new job refreshes.
                if (isActive) startLoad()
            }
        }
    }

    /**
     * Runs `moon query projects` and `moon task-graph` again. The two commands run at the same time. If a load runs now, the function cancels it and starts a new load.
     * The function also cancels a refresh that [scheduleRefresh] started. Thus a manual refresh does not cause a second refresh.
     */
    @Synchronized
    fun refresh() {
        pending?.cancel()
        pending = null
        startLoad()
    }

    /** Starts a new load. If a load runs now, the function cancels it. Call this function only with the lock of the service. */
    private fun startLoad() {
        val previous = job
        // Cancel the previous load now. Thus the moon processes of two loads do not run at the same time for a long time.
        previous?.cancel()
        // Show the Loading state before the function returns, not when the new coroutine starts.
        // The state keeps the last successful load. Thus the tree, **Search Everywhere**, and **Run Anything** keep the tasks during the load.
        // The state also keeps the failure of the last refresh. Thus the user can see the error during the load.
        val current = _state.value
        setState(TasksState.Loading(current.lastLoaded, current.refreshFailure))
        // Read the inputs now. Thus a later change of these values does not go into this load.
        val projectDirFn = projectDir
        val findExecutableFn = findExecutable
        val queryProjectsFn = queryProjects
        val taskGraphFn = taskGraph
        // The load runs moon, reads the disk, and compares the task graphs. Thus it does this work on a background thread.
        job = scope.launch(Dispatchers.IO) {
            previous?.join()
            val dir = projectDirFn()
            val executables = project.service<MoonExecutableService>()
            val root = executables.workspaceRoot(dir)
            // The code gets the last successful load after the old load stops. The old load can set its result before it stops.
            val last = _state.value.lastLoaded
            // The service gives this root to the listener before moon starts. Thus a change during the load also causes a refresh.
            watchConfig(root, dir, last)
            // Find moon one time for the two commands. The runs also use the result of a successful load. Refer to MoonExecutableService.lastSuccessfulLoad.
            val settingsPath = executables.settingsPath
            val searchResult = root?.let { findOnce(findExecutableFn, settingsPath, it) }
            val executable = searchResult?.getOrNull()?.executable
            val location = if (root != null && executable != null) MoonLocation(root, executable, settingsPath) else null
            // Start moon task-graph now. Thus the two moon processes run at the same time.
            // The task graph runs in a child coroutine of the load. Thus a new load also cancels it.
            val graph = location?.let { async { TasksLoader.loadTaskGraph(it.workspaceRoot) { _ -> taskGraphFn(it) } } }
            // Without an executable, the query gives NotFound, or throws the error of the search again.
            // TasksLoader changes this error to UnexpectedError. Thus a search error gives the same state as an error of the query.
            val query: suspend (Path) -> CliResult = { _ ->
                location?.let { queryProjectsFn(it) } ?: CliResult.NotFound(searchResult?.getOrThrow()?.examined.orEmpty())
            }
            // A load with the same result gives the last instance. Thus the users of the state do not repeat their work for it.
            val result = TasksLoader.loadTasksIn(root, query, last)
            // A failure after a successful load gives Stale. Thus the tree keeps the last correct tasks.
            // NoWorkspace does not keep the last load, because the old tasks are not correct.
            val state = if (result is TasksState.Failure && last != null) TasksState.Stale(last, result) else result
            // A failed load keeps the last successful load. Then the watch does not change.
            if (state.lastLoaded !== last) watchConfig(root, dir, state.lastLoaded)
            // A failed load keeps the location of the last successful load, the same as the tree keeps its tasks.
            // Set the location before the state. Thus a run after the change of the state uses the new location.
            when (state) {
                is TasksState.Loaded -> executables.setLastSuccessfulLoad(location)
                TasksState.NoWorkspace -> executables.setLastSuccessfulLoad(null)
                else -> {}
            }
            if (state is TasksState.Loaded && graph != null) {
                // The tree and the run icons do not use the task graph. Thus the service shows the tasks before this command completes.
                // If the task graph is available now, the service sets one state. Thus the users of the state do their work only one time.
                if (!graph.isCompleted) setState(state)
                setState(state.withTaskGraph(graph.await()))
            } else {
                // A failed load does not change the task graph. Thus the service stops moon task-graph.
                graph?.cancel()
                setState(state)
            }
        }
    }

    /**
     * Calls [find] with [settingsPath] and [root]. The result keeps an [Exception] of [find].
     * [TasksLoader.loadTasksIn] handles the same exceptions. An [Error] goes to the caller.
     */
    private fun findOnce(find: (String, Path) -> MoonExecutableSearch, settingsPath: String, root: Path): Result<MoonExecutableSearch> =
        try {
            Result.success(find(settingsPath, root))
        } catch (e: Exception) {
            Result.failure(e)
        }

    /**
     * Gives a copy of this state with [graph]. If the task graph did not change, the function gives this instance.
     * The copy keeps the index of this state.
     */
    private fun TasksState.Loaded.withTaskGraph(graph: TaskGraph?): TasksState.Loaded =
        if (graph == taskGraph) this else copy(taskGraph = graph)

    /** Sets [configWatch] for [root] and [projectDir]. The sources come from [last], the result of the last successful load. */
    private fun watchConfig(root: Path?, projectDir: Path?, last: TasksState.Loaded?) {
        configWatch = ConfigWatch(root, projectDir, last?.tasks?.sources.orEmpty())
    }

    private suspend fun queryProjects(location: MoonLocation): CliResult =
        MoonCli.queryProjects(location.executable, location.workspaceRoot, timeoutMillis())

    private suspend fun taskGraph(location: MoonLocation): CliResult =
        MoonCli.taskGraph(location.executable, location.workspaceRoot, timeoutMillis())

    /**
     * Runs [command] in [root] with the executable from [MoonExecutableService.executableFor].
     * Each call gets the current time limit from [timeoutMillis]. The schema service uses this function.
     */
    internal suspend fun runMoon(root: Path, command: suspend (Path, Path, Int) -> CliResult): CliResult {
        val search = project.service<MoonExecutableService>().executableFor(root)
        val executable = search.executable ?: return CliResult.NotFound(search.examined)
        return command(executable, root, timeoutMillis())
    }

    /** Gives the time limit from [MoonSettings] in milliseconds. */
    internal fun timeoutMillis(): Int = project.service<MoonSettings>().timeoutSeconds * 1000

    /**
     * Cancels the load, waits until it stops, and sets the state to [TasksState.Loading] without the last successful load.
     * Also cancels the refresh that waits, removes the data of the last successful load from [configWatch],
     * resets [MoonExecutableService],
     * and sets [projectDir], [findExecutable], [queryProjects], [taskGraph], and [refreshDelay] to their default values. Only tests use this function.
     * Call it only on the test thread.
     */
    @TestOnly
    internal suspend fun resetForTests() {
        val previous = synchronized(this) {
            projectDir = defaultProjectDir
            findExecutable = defaultFindExecutable
            queryProjects = defaultQueryProjects
            taskGraph = defaultTaskGraph
            refreshDelay = REFRESH_DELAY
            pending?.cancel()
            pending = null
            job.also { job = null }
        }
        previous?.cancelAndJoin()
        configWatch = ConfigWatch(null, null)
        project.service<MoonExecutableService>().resetForTests()
        setState(TasksState.Loading(null))
    }

    internal companion object {
        /** The default value of [refreshDelay]. */
        val REFRESH_DELAY: Duration = 1.seconds
    }
}

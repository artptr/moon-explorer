package io.github.artptr.moonexplorer.model

import com.intellij.openapi.diagnostic.thisLogger
import io.github.artptr.moonexplorer.cli.CliFailure
import io.github.artptr.moonexplorer.cli.CliResult
import java.nio.file.Path
import kotlin.coroutines.cancellation.CancellationException

/** Gets the tasks of the workspace and gives the applicable [TasksState]. */
object TasksLoader {

    /**
     * Gives the state after a successful load of [tasks] in the workspace [root]. The function finds the configuration files on the disk.
     * The state contains [root] as an absolute and normalized path. Thus the users of the state do not normalize it again.
     * [last] is the result of the last successful load, or null. The new state keeps the task graph of [last] until [loadTaskGraph] gives the new task graph.
     * If [last] has the same tasks, root, and configuration files, the function gives [last] and does not make a new state.
     * Thus the state does not make its index again, and the users of the state do not repeat their work for it.
     * Call this function on a background thread.
     */
    internal fun loadedState(tasks: WorkspaceTasks, root: Path, last: TasksState.Loaded? = null): TasksState.Loaded {
        val normalizedRoot = root.toAbsolutePath().normalize()
        val configFiles = findExistingConfigFiles(tasks, normalizedRoot)
        if (last != null && last.root == normalizedRoot && last.configFiles == configFiles && last.tasks == tasks) return last
        return TasksState.Loaded(tasks, normalizedRoot, configFiles, last?.taskGraph)
    }

    /**
     * Runs [queryProjects] and reads the output. [root] is the workspace root, in which [queryProjects] runs moon.
     * If [root] is null, the function gives [TasksState.NoWorkspace] and does not call [queryProjects].
     * The output of `moon query projects` contains the tasks, the `stack` value, and the `layer` value of each project.
     * After a success, the function finds the configuration files on the disk.
     * [last] is the result of the last successful load, or null. If the new result is the same as [last], the function gives [last].
     * The state keeps the task graph of [last] until [loadTaskGraph] gives the new task graph.
     * Thus the dependents do not go from the state during a refresh. Call this function on a background thread.
     */
    suspend fun loadTasksIn(root: Path?, queryProjects: suspend () -> CliResult, last: TasksState.Loaded? = null): TasksState {
        if (root == null) return TasksState.NoWorkspace
        return try {
            when (val result = queryProjects()) {
                is CliResult.Success -> loadedState(QueryProjectsParser.parse(result.stdout), root, last)
                is CliFailure -> TasksState.MoonFailed(moonFailure(result))
            }
        } catch (e: MoonOutputException) {
            TasksState.InvalidOutput(e.problem)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // An unexpected error must not keep the tool window in the Loading state.
            thisLogger().warn("Cannot get the moon tasks", e)
            TasksState.UnexpectedError
        }
    }

    /**
     * Runs [taskGraph] and reads the output. Gives null if the command fails or if the plugin cannot read the output.
     * Call this function on a background thread.
     */
    suspend fun loadTaskGraph(taskGraph: suspend () -> CliResult): TaskGraph? = try {
        when (val result = taskGraph()) {
            is CliResult.Success -> TaskGraphParser.parse(result.stdout).also { if (it == null) thisLogger().warn("The output of moon task-graph has no task data") }

            is CliFailure -> {
                thisLogger().warn("Cannot get the moon task graph: $result")
                null
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The tree and the run icons do not use the task graph. Thus an error in the graph must not stop the load.
        thisLogger().warn("Cannot get the moon task graph", e)
        null
    }

    private fun moonFailure(result: CliFailure): MoonFailure = when (result) {
        is CliResult.NotFound -> MoonFailure.NotFound(result.examined)
        is CliResult.Failed -> MoonFailure.Error(result.message)
        is CliResult.ExitCode -> MoonFailure.ExitCode(result.code)
        CliResult.Cancelled -> MoonFailure.Cancelled
        is CliResult.StartFailed -> MoonFailure.StartFailed(result.detail)
        CliResult.TimedOut -> MoonFailure.TimedOut
    }
}

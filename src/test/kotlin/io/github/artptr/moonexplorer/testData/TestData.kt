package io.github.artptr.moonexplorer.testData

import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import io.github.artptr.moonexplorer.model.QueryProjectsParser
import io.github.artptr.moonexplorer.model.TaskGraph
import io.github.artptr.moonexplorer.model.TaskGraphParser
import io.github.artptr.moonexplorer.model.TasksLoader
import io.github.artptr.moonexplorer.model.TasksState
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import java.io.File
import java.nio.file.Path

/** Paths to the test data in `src/test/testData/`. Refer to `docs/development.md`. */
object TestData {
    /** Gradle sets the property `moonExplorer.testData`. Without it, the path is relative to the repository root. */
    private val root = File(System.getProperty("moonExplorer.testData") ?: "src/test/testData")

    /** The test workspace with sample data. */
    val workspace = File(root, "workspace")

    /** The absolute path of [workspace]. The plugin gives this path as the workspace root. */
    val workspaceRoot: Path get() = workspace.toPath().toAbsolutePath().normalize()

    /** Reads the file [path] from [workspace]. [path] is a path from the workspace root, for example `apps/web/moon.yml`. */
    fun workspaceText(path: String): String = File(workspace, path).readText()

    /** Gives the absolute path of the file [path] of [workspace]. [path] is a path from the workspace root, for example `apps/web/moon.yml`. */
    fun workspacePath(path: String): Path = workspaceRoot.resolve(path)

    /** Gives the file [path] of [workspace] in the VFS. [path] is a path from the workspace root, for example `apps/web/moon.yml`. */
    fun workspaceVirtualFile(path: String): VirtualFile =
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(workspaceRoot.resolve(path)) ?: error("No file $path in the test workspace")

    /**
     * A small workspace for the tests of the run icons in the editor. It has a project file `moon.yaml` with a quoted key,
     * and a file in `.moon/tasks/` that only one project inherits. The tests copy it to a temporary directory, because they change the files.
     */
    val gutterWorkspace = File(root, "gutter-workspace")

    /** The recorded moon CLI output for the test workspace. */
    val moon = File(root, "moon")

    /** Reads a recorded file from [moon]. */
    fun recorded(name: String): String = File(moon, name).readText()

    /**
     * The recorded moon CLI output of the minimum moon version that the plugin operates with. `moon-minimum/moon-version.txt` gives this version.
     * Do not change these files when you record the output of a newer moon version. Refer to `docs/development.md`.
     */
    val moonMinimum = File(root, "moon-minimum")

    /** Reads a recorded file from [moonMinimum]. */
    fun recordedMinimum(name: String): String = File(moonMinimum, name).readText()

    // The values are immutable. Thus all tests share one parsed value, and the tests do not parse the recorded files again.
    private val taskGraph by lazy { TaskGraphParser.parse(recorded("task-graph.json")) ?: error("The recorded task graph has no data") }
    private val tasks by lazy { QueryProjectsParser.parse(recorded("query-projects.json")) }
    private val state by lazy { loadedState(tasks) }

    /** The task graph of the recorded `moon task-graph --json` output. */
    fun recordedTaskGraph(): TaskGraph = taskGraph

    /** The projects and tasks of the recorded `moon query projects` output. */
    fun recordedTasks(): WorkspaceTasks = tasks

    /** The state after a successful load of the recorded `moon query projects` output in [workspace]. */
    fun recordedState(): TasksState.Loaded = state

    /**
     * The state after a successful load of [tasks] in [root]. The loader makes the state. Thus it contains the configuration files on the disk.
     * [taskGraph] has the value that `prepareForTests` gives to the service.
     */
    fun loadedState(tasks: WorkspaceTasks, root: Path = workspaceRoot, taskGraph: TaskGraph? = recordedTaskGraph()): TasksState.Loaded =
        TasksLoader.loadedState(tasks, root).copy(taskGraph = taskGraph)
}

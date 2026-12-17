package io.github.artptr.moonexplorer.model

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.toNioPathOrNull
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator
import java.nio.file.Files
import java.nio.file.Path

/**
 * A configuration file of a task or a project. [path] is absolute.
 * [taskId] is the task key to find in the file. In an inherited file, it is the global task ID.
 * If [taskId] is null, the IDE opens the file at the first line.
 * The plugin keeps [taskId] for a file in any format. The function that opens the file finds the key if it can. Refer to `config.openConfigFile`.
 */
data class SourceFile(val path: Path, val taskId: String?)

/**
 * The configuration files that existed on the disk at the time of a load. The paths are absolute and normalized.
 * [projects] gives the configuration file of each project ID with tasks, for example `moon.yml`. A project without this file is not in the map.
 * [inherited] gives the path of each file of [TaskConfigs.inheritedLayers] that exists. The key is the value from moon, for example `.moon/tasks/all.yml`.
 * When a configuration file changes, the plugin loads the tasks again. After a successful load, the plugin finds the files again.
 */
data class ExistingConfigFiles(val projects: Map<String, Path>, val inherited: Map<String, Path>)

/**
 * Finds the configuration files of the projects and the tasks of [tasks] in the workspace [root]. [root] must be absolute and normalized.
 * The loader calls this function one time for each load. Thus the actions do not read the disk to find the files.
 * The function examines the projects with tasks in the tree, and the projects with task configurations.
 * A project with only internal tasks is not in the tree, but the hints of the inherited files can show it.
 * The function reads the disk. Call it on a background thread.
 */
internal fun findExistingConfigFiles(tasks: WorkspaceTasks, root: Path): ExistingConfigFiles {
    val withTasks = tasks.projects.mapTo(HashSet()) { it.id } + tasks.taskConfigs.keys
    val projects = tasks.sources.filter { it.id in withTasks }.mapNotNull { source ->
        val file = resolveInRoot(root, source.source)?.let { MoonWorkspaceLocator.findConfigFile(it, MoonWorkspaceLocator.PROJECT_CONFIG) }
        file?.let { source.id to it }
    }.toMap()
    // Many projects inherit the same files. Thus the function examines each file only one time.
    val inherited = tasks.taskConfigs.values.asSequence()
        .flatMap { configs -> configs.inheritedLayers.values.asSequence().flatten() }
        .map { it.file }
        .distinct()
        .mapNotNull { layer -> resolveInRoot(root, layer)?.takeIf(Files::isRegularFile)?.let { layer to it } }
        .toMap()
    return ExistingConfigFiles(projects, inherited)
}

/** Gives the path of [path] from the workspace root, with `/` as the separator. Example: `.moon/tasks/all.yml`. */
fun TasksState.Loaded.workspacePath(path: Path): String =
    vfsPath(if (path.startsWith(root)) root.relativize(path) else path)

/**
 * Gives the files that contain the configuration of the task [target], for example `web:build`. The configuration file of the project is the first file.
 * The inherited files from `.moon/tasks/` follow, in the sequence that moon uses.
 * The list contains only the files in [TasksState.Loaded.configFiles]. Thus the function does not read the disk.
 */
fun taskSourceFiles(state: TasksState.Loaded, target: String): List<SourceFile> {
    val projectId = targetProjectId(target)
    val taskId = targetTaskId(target)
    val configs = state.tasks.taskConfigs[projectId] ?: return emptyList()
    val own = if (taskId in configs.ownTasks) projectSourceFile(state, projectId, taskId) else null
    // The task key in an inherited file is the global task ID. It is different from the task ID if the project renames the task.
    val layers = configs.inheritedLayers[taskId].orEmpty().mapNotNull { layer ->
        state.configFiles.inherited[layer.file]?.let { SourceFile(it, layer.globalId) }
    }
    return (listOfNotNull(own) + layers).distinctBy { it.path }
}

/**
 * Gives the configuration file of the project [projectId] with the task key [taskId]. If [taskId] is null, the IDE opens the file at the first line.
 * Gives null if the project had no configuration file at the time of the load. The function does not read the disk.
 */
fun projectSourceFile(state: TasksState.Loaded, projectId: String, taskId: String? = null): SourceFile? =
    state.configFiles.projects[projectId]?.let { SourceFile(it, taskId) }

/** The targets that a task key in a configuration file runs. Refer to [InheritanceIndex.targets]. */
sealed interface TaskKeyTargets {
    /** A task key in the configuration file of a project, for example `moon.yml`. The key runs [target]. */
    data class Single(val target: String) : TaskKeyTargets

    /**
     * A task key in an inherited file in `.moon/tasks/`. [targets] contains the target of each project that inherits the task from the file,
     * if the user can run the task. Refer to [GlobalTaskInheritance.targets]. The targets are in [ID_ORDER] of the projects. The list is not empty.
     * If a project renames the global task, the target has the task ID of the project, for example `web:tsc` for the key `typecheck`.
     * The tooltip shows the number of targets.
     */
    data class Shared(val targets: List<String>) : TaskKeyTargets
}

/** Gives the path of this file in the form of the paths of [ExistingConfigFiles]: absolute and normalized. Gives null if the file is not on the disk. */
internal fun VirtualFile.configFilePath(): Path? = toNioPathOrNull()?.toAbsolutePath()?.normalize()

package io.github.artptr.moonexplorer.settings

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.cli.MoonExecutableLocator
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator
import io.github.artptr.moonexplorer.cli.SearchEnvironment
import kotlinx.coroutines.CoroutineScope
import java.nio.file.Path

/**
 * The workspace root and the `moon` executable of a successful load. [workspaceRoot] is absolute and normalized.
 * [settingsPath] is the path from the settings that the search for [executable] used.
 */
data class MoonLocation(val workspaceRoot: Path, val executable: Path, val settingsPath: String)

/**
 * Finds the `moon` executable for the IDE project. All moon commands of the plugin use this executable.
 * [scope] is the coroutine scope of the service. The settings page uses it to find moon on a background thread.
 */
@Service(Service.Level.PROJECT)
class MoonExecutableService(private val project: Project, val scope: CoroutineScope) {

    /** The path to moon from the plugin settings. An empty value tells the plugin to find moon automatically. */
    internal val settingsPath: String get() = project.service<MoonSettings>().executablePath

    /** The location of the last successful load, or null. Refer to [lastLoad]. */
    @Volatile
    private var lastLoadLocation: MoonLocation? = null

    /**
     * Gives the workspace root and the executable of the last successful load. The runs use these values.
     * Thus a run uses the same workspace as the tree, and the plugin does not find moon again for each run.
     * Gives null if no load is complete, or if the path in the settings changed after the load. Then the caller finds the values again.
     */
    fun lastLoad(): MoonLocation? = lastLoadLocation?.takeIf { it.settingsPath == settingsPath }

    /** Sets the value of [lastLoad]. [MoonTasksService][io.github.artptr.moonexplorer.model.MoonTasksService] calls this function after each load. */
    internal fun setLastLoad(location: MoonLocation?) {
        lastLoadLocation = location
    }

    /**
     * Gives the executable for the workspace [root]. If [root] is the root of [lastLoad], the function gives the executable of [lastLoad].
     * If not, it finds moon again. Call this function on a background thread.
     */
    fun executableFor(root: Path): MoonExecutableSearch =
        lastLoad()?.takeIf { it.workspaceRoot == root }?.let { MoonExecutableSearch(it.executable, emptyList()) } ?: findInWorkspace(root)

    /**
     * Finds moon with [settingsPath] and the workspace root of the IDE project. The settings page gives the text of its field.
     * Call this function on a background thread.
     */
    fun find(settingsPath: String): MoonExecutableSearch = find(settingsPath, projectDir())

    /**
     * Finds moon with the path from the settings in [workspaceRoot]. Use this function if the caller has the workspace root.
     * Call this function on a background thread.
     */
    fun findInWorkspace(workspaceRoot: Path?): MoonExecutableSearch = MoonExecutableLocator.find(settingsPath, workspaceRoot)

    /**
     * Gives the workspace root for [projectDir], or null if [projectDir] is not in a moon workspace.
     * The default value of [projectDir] is the directory of the IDE project. Call this function on a background thread.
     */
    fun workspaceRoot(projectDir: Path? = projectDir()): Path? = projectDir?.let(MoonWorkspaceLocator::findWorkspaceRoot)

    /** Finds the workspace root from [projectDir] and then finds moon in [env]. Tests give the values. */
    internal fun find(
        settingsPath: String,
        projectDir: Path?,
        env: SearchEnvironment = SearchEnvironment.current(),
    ): MoonExecutableSearch = MoonExecutableLocator.find(settingsPath, workspaceRoot(projectDir), env)

    /** Gives the directory of the IDE project, or null if the project has no directory. */
    internal fun projectDir(): Path? = project.basePath?.let(Path::of)
}

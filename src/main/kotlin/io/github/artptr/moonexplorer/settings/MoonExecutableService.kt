package io.github.artptr.moonexplorer.settings

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.cli.MoonExecutableLocator
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator
import io.github.artptr.moonexplorer.cli.SearchEnvironment
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.annotations.TestOnly
import java.nio.file.Path

/**
 * The workspace root and the `moon` executable of a successful load. [workspaceRoot] is absolute and normalized.
 * [settingsPath] is the path from the settings that the search for [executable] used.
 */
data class MoonLocation(val workspaceRoot: Path, val executable: Path, val settingsPath: String)

/**
 * Finds the `moon` executable for the IDE project. All moon commands of the plugin use this executable.
 * The service also keeps the workspace root and the executable of the last successful load. Refer to [lastSuccessfulLoad].
 * [scope] is the coroutine scope of the service. The settings page uses it to find moon on a background thread.
 */
@Service(Service.Level.PROJECT)
class MoonExecutableService(private val project: Project, val scope: CoroutineScope) {

    /** The path to moon from the plugin settings. An empty value tells the plugin to find moon automatically. */
    internal val settingsPath: String get() = project.service<MoonSettings>().executablePath

    private val defaultSearch: (String, Path?) -> MoonExecutableSearch = { settingsPath, root -> MoonExecutableLocator.find(settingsPath, root) }

    /**
     * Finds moon with the path from the settings (the first argument) in the workspace root (the second argument).
     * Tests change this value to a fake. Thus the tests do not use the environment of the IDE. Refer to [resetForTests].
     * Change it only on the test thread, before the load or the call that finds moon.
     * The settings page does not use this value. Refer to [find].
     */
    internal var search: (String, Path?) -> MoonExecutableSearch = defaultSearch

    private val defaultProjectDir: () -> Path? = { project.basePath?.let(Path::of) }

    /**
     * Gives the directory of the IDE project. The directory of the light test project is not in a moon workspace.
     * Thus tests change this value to the test workspace. Change it only on the test thread, before the call that finds the workspace root.
     */
    internal var projectDirProvider: () -> Path? = defaultProjectDir

    /** The location of the last successful load, or null. Refer to [lastSuccessfulLoad]. */
    @Volatile
    private var lastLoadLocation: MoonLocation? = null

    /**
     * Gives the workspace root and the executable of the last successful load. The runs use these values.
     * Thus a run uses the same workspace as the tree, and the plugin does not find moon again for each run.
     * Gives null if no load is complete, or if the path in the settings changed after the load. Then the caller finds the values again.
     */
    fun lastSuccessfulLoad(): MoonLocation? = lastLoadLocation?.takeIf { it.settingsPath == settingsPath }

    /**
     * Sets the value of [lastSuccessfulLoad]. [MoonTasksService][io.github.artptr.moonexplorer.model.MoonTasksService] calls this function
     * after a successful load, and with null after a load that found no workspace.
     */
    internal fun setLastSuccessfulLoad(location: MoonLocation?) {
        lastLoadLocation = location
    }

    /**
     * Gives the executable for the workspace [root]. If [root] is the root of [lastSuccessfulLoad], the function gives the executable of [lastSuccessfulLoad].
     * If not, it finds moon again. Call this function on a background thread.
     */
    fun executableFor(root: Path): MoonExecutableSearch =
        lastSuccessfulLoad()?.takeIf { it.workspaceRoot == root }?.let { MoonExecutableSearch(it.executable, emptyList()) } ?: findInWorkspace(root)

    /**
     * Finds moon with [settingsPath] and the workspace root of the IDE project. The settings page gives the text of its field.
     * Call this function on a background thread.
     */
    fun find(settingsPath: String): MoonExecutableSearch = find(settingsPath, projectDir())

    /**
     * Finds moon with the path from the settings in [workspaceRoot]. Use this function if the caller has the workspace root.
     * Call this function on a background thread.
     */
    fun findInWorkspace(workspaceRoot: Path?): MoonExecutableSearch = search(settingsPath, workspaceRoot)

    /**
     * Gives the workspace root for [projectDir], or null if [projectDir] is not in a moon workspace.
     * The default value of [projectDir] is the directory of the IDE project. Call this function on a background thread.
     */
    fun workspaceRoot(projectDir: Path? = projectDir()): Path? = projectDir?.let(MoonWorkspaceLocator::findWorkspaceRoot)

    /**
     * Finds the workspace root from [projectDir] and then finds moon in [env]. Tests give the values.
     * This function does not use [search], because it uses [env]. Thus a fake [search] does not change its result.
     */
    internal fun find(
        settingsPath: String,
        projectDir: Path?,
        env: SearchEnvironment = SearchEnvironment.current(),
    ): MoonExecutableSearch = MoonExecutableLocator.find(settingsPath, workspaceRoot(projectDir), env)

    /** Removes the location of the last successful load, and sets [search] and [projectDirProvider] to their default values. Only tests use this function. */
    @TestOnly
    internal fun resetForTests() {
        search = defaultSearch
        projectDirProvider = defaultProjectDir
        lastLoadLocation = null
    }

    /** Gives the directory of the IDE project, or null if the project has no directory. Refer to [projectDirProvider]. */
    internal fun projectDir(): Path? = projectDirProvider()
}

package io.github.artptr.moonexplorer.model

import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.util.io.FileUtil
import com.intellij.util.containers.CollectionFactory
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator.MOON_DIR
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator.PROJECT_CONFIG
import io.github.artptr.moonexplorer.cli.MoonWorkspaceLocator.WORKSPACE_CONFIG
import java.nio.file.Path

/**
 * The data that [MoonConfigFiles] uses to find a change of the moon configuration.
 * [root] is the workspace root of the last load, or null if the plugin did not find a workspace. [projectDir] is the IDE project directory.
 * [sources] contains the locations of the projects from the last successful load.
 * The constructor prepares the paths one time, as strings with `/` as the separator, as in the paths of the VFS.
 * Thus the VFS listener compares strings and does not make a [Path] for each event.
 */
class ConfigWatch(root: Path?, projectDir: Path?, val sources: List<ProjectSource> = emptyList()) {
    val root: Path? = root?.toAbsolutePath()?.normalize()
    val projectDir: Path? = projectDir?.toAbsolutePath()?.normalize()

    /** The root and its directories as strings, or null if [root] is null. */
    internal val rootDirs: RootDirs? = this.root?.let { RootDirs(vfsPath(it)) }

    /** The project directory with `/` as the separator. */
    internal val projectDirPrefix: String? = this.projectDir?.let(::vfsPath)

    /**
     * The project directories of [sources] and all their parent directories in [root]. A source that is not a valid path on this computer
     * is not in the set. The VFS listener does one lookup for each structural event, not one comparison for each project.
     * The set uses the same case rule as [FileUtil.startsWith]. Thus the prefixes of the root and of the project directories use the same rule.
     * The names of the configuration files, for example `moon.yml`, also use this rule. Refer to [MoonConfigFiles.isConfigChange].
     */
    internal val sourceDirs: Set<String> = CollectionFactory.createFilePathSet().also { set ->
        val r = this.root ?: return@also
        sources.asSequence()
            .mapNotNull { resolveInRoot(r, it.source) }
            .flatMap { dir -> generateSequence(dir) { it.parent }.takeWhile { it.startsWith(r) } }
            .mapTo(set, ::vfsPath)
    }

    /**
     * The workspace root and the directories in it that [MoonConfigFiles] and the schema mapping examine. All values use `/` as the separator.
     */
    internal class RootDirs(val root: String) {
        /** The directory `.moon` in the root. */
        val moonDir: String = vfsChild(root, MOON_DIR)

        /** The directory `.moon/cache` in the root. moon writes to this directory. A change in it does not change the configuration. */
        val moonCache: String = vfsChild(moonDir, CACHE_DIR)

        private companion object {
            const val CACHE_DIR = "cache"
        }
    }
}

/** Gives [path] with `/` as the separator, as in the paths of the VFS. */
internal fun vfsPath(path: Path): String = FileUtil.toSystemIndependentName(path.toString())

/** Adds [name] to the VFS path [dir]. A root directory, for example `/` or `C:/`, already ends with `/`. */
internal fun vfsChild(dir: String, name: String): String = if (dir.endsWith('/')) "$dir$name" else "$dir/$name"

/**
 * True if the file system ignores the case of names, for example the default file systems of macOS and Windows.
 * Then moon can read `Moon.yml` when it looks for `moon.yml`. [FileUtil.startsWith] and [FileUtil.namesEqual] use the same rule.
 */
internal val IGNORE_FILE_NAME_CASE: Boolean = !SystemInfo.isFileSystemCaseSensitive

/** Finds the changes of the moon configuration files after which the tree shows old tasks. */
object MoonConfigFiles {

    private val PROJECT_FILE_SUFFIXES = configFileSuffixes("/$PROJECT_CONFIG")
    private val WORKSPACE_FILE_SUFFIXES = configFileSuffixes("/$MOON_DIR/$WORKSPACE_CONFIG")

    /** Gives `<base>.<ext>` for each extension that moon accepts. */
    private fun configFileSuffixes(base: String) = MoonWorkspaceLocator.CONFIG_FILE_EXTENSIONS.map { "$base.$it" }

    /**
     * Gives the item of [suffixes] at the end of [path], or null if no item agrees. If [ignoreCase] is true, the comparison ignores the case.
     * The function uses an index and not an iterator. Thus it makes no new object.
     */
    internal fun matchingSuffix(path: String, suffixes: List<String>, ignoreCase: Boolean = IGNORE_FILE_NAME_CASE): String? {
        for (i in suffixes.indices) {
            val suffix = suffixes[i]
            if (path.endsWith(suffix, ignoreCase)) return suffix
        }
        return null
    }

    /**
     * Gives true if a change of [path] can change the output of `moon query projects`. [path] is a path of the VFS, with `/` as the separator.
     * For a move or a rename, call the function for the old path and for the new path.
     * A project directory or one of its parent directories applies. Thus the deletion of a project applies, also without an event for its `moon.yml`.
     * Set [structural] to false for a change of the content of a file. Such a change cannot make or delete a directory.
     * The function does not read files and makes no [Path]. It compares only strings. Thus you can call it in a VFS listener.
     * For a change of the content of a file that is not a configuration file, it makes no new object.
     * The names of the configuration files and the directories use the same case rule as the file system.
     *
     * **NOTE:** If `git checkout` makes a new project directory, the VFS can send an event only for the directory, not for its `moon.yml`.
     * The function does not see the `moon.yml` file. A later change or a manual refresh corrects the tree.
     */
    fun isConfigChange(path: String, watch: ConfigWatch, structural: Boolean = true): Boolean {
        // A new workspace file can make a workspace or a nearer workspace root, for example after `moon init` in a subdirectory.
        if (isWorkspaceFileForProject(path, watch.projectDirPrefix)) return true
        val dirs = watch.rootDirs ?: return false
        if (!FileUtil.startsWith(path, dirs.root)) return false
        if (FileUtil.startsWith(path, dirs.moonDir)) return !FileUtil.startsWith(path, dirs.moonCache)
        if (matchingSuffix(path, PROJECT_FILE_SUFFIXES) != null) return true
        return structural && path in watch.sourceDirs
    }

    /**
     * Gives true if [path] is `.moon/workspace.<ext>` in [projectDir] or in one of its parent directories.
     * The plugin looks for the workspace root in these directories.
     */
    private fun isWorkspaceFileForProject(path: String, projectDir: String?): Boolean {
        if (projectDir == null) return false
        val suffix = matchingSuffix(path, WORKSPACE_FILE_SUFFIXES) ?: return false
        // For `/.moon/workspace.yml`, the substring is empty. For `C:/.moon/workspace.yml`, it is `C:`.
        val dir = path.substring(0, path.length - suffix.length).ifEmpty { "/" }
        return FileUtil.startsWith(projectDir, dir)
    }
}

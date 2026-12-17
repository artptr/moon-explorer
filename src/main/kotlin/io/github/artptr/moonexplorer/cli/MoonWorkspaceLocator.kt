package io.github.artptr.moonexplorer.cli

import com.intellij.openapi.util.SystemInfo
import java.nio.file.Files
import java.nio.file.Path

/** Finds the root directory of a moon workspace. */
object MoonWorkspaceLocator {

    /** The file extensions that moon accepts for its configuration files, for example `.moon/workspace.*` and `moon.*`. */
    internal val CONFIG_FILE_EXTENSIONS = listOf("yml", "yaml", "json", "jsonc", "pkl", "hcl", "toml")

    /** The directory of the workspace configuration in the workspace root. */
    internal const val MOON_DIR = ".moon"

    /** The base name of the workspace configuration file in [MOON_DIR], for example `workspace.yml`. */
    internal const val WORKSPACE_CONFIG = "workspace"

    /** The base name of the configuration file of a project, for example `moon.yml`. */
    internal const val PROJECT_CONFIG = "moon"

    /**
     * Goes up from [start] through its parent directories and gives the first workspace root.
     * A workspace root has a `.moon/` directory with a `workspace.*` file.
     * The function does not accept a `.moon/` directory without this file. Thus the function does not use `~/.moon`, the moon home directory.
     * Call this function on a background thread.
     */
    fun findWorkspaceRoot(start: Path): Path? =
        generateSequence(start.toAbsolutePath().normalize()) { it.parent }.firstOrNull(::isWorkspaceRoot)

    /**
     * Gives the file `<baseName>.<ext>` in [dir] with the first extension of [CONFIG_FILE_EXTENSIONS] that exists, for example `moon.yml`.
     * Gives null if no file exists. Call this function on a background thread.
     *
     * If the file system ignores the case of names, the name of the file on the disk can be different, for example `Moon.yml`.
     * Then the function gives the name on the disk. The paths of the VFS also have this name, and [Path.equals] compares the names with the case.
     * Thus the editor finds the file in the loaded data. The function does not change [dir] and does not follow a symbolic link.
     * If the file system does not ignore the case, the name that exists is the name on the disk. Then the function does not read [dir].
     */
    internal fun findConfigFile(dir: Path, baseName: String): Path? {
        val file = configFiles(dir, baseName).firstOrNull(Files::isRegularFile) ?: return null
        if (SystemInfo.isFileSystemCaseSensitive) return file
        return nameOnDisk(dir, file.fileName.toString())?.let(dir::resolve) ?: file
    }

    /** Gives `<baseName>.<ext>` in [dir] for each extension of [CONFIG_FILE_EXTENSIONS], in the sequence of the list. */
    private fun configFiles(dir: Path, baseName: String): Sequence<Path> =
        CONFIG_FILE_EXTENSIONS.asSequence().map { dir.resolve("$baseName.$it") }

    /**
     * Gives the name of the entry [name] of [dir] as the disk has it, or null if the function cannot read [dir].
     * An entry with the same case has priority. A volume can be case-sensitive also if [SystemInfo.isFileSystemCaseSensitive] is false.
     * The function reads only [dir]. [Path.toRealPath] also reads all parent directories if the file system ignores the case.
     */
    private fun nameOnDisk(dir: Path, name: String): String? {
        // The value is null if the directory was deleted after the check. The next load finds the files again.
        val names = dir.toFile().list { _, entry -> entry.equals(name, ignoreCase = true) } ?: return null
        return names.firstOrNull { it == name } ?: names.firstOrNull()
    }

    /** Gives true if [dir] has a `.moon/` directory with a `workspace.*` file. The function needs no name on the disk. Thus it does not read the directory. */
    private fun isWorkspaceRoot(dir: Path): Boolean {
        val moonDir = dir.resolve(MOON_DIR)
        return Files.isDirectory(moonDir) && configFiles(moonDir, WORKSPACE_CONFIG).any(Files::isRegularFile)
    }
}

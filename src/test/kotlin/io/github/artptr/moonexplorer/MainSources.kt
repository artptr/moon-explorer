package io.github.artptr.moonexplorer

import org.junit.Assert.assertTrue
import java.io.File

/** The main Kotlin sources of the plugin. The boundary tests read them. */
object MainSources {

    /** Gradle sets the property `moonExplorer.mainSources`. Without it, the path is relative to the repository root. */
    val root = File(System.getProperty("moonExplorer.mainSources") ?: "src/main/kotlin")

    /** The directory of the root package of the plugin. */
    val pluginDir = File(root, "io/github/artptr/moonexplorer")

    /** Gives the directory of the subpackage [name] of the plugin. */
    fun packageDir(name: String) = File(pluginDir, name)

    /** Gives all Kotlin files in [dir] and its subdirectories. Fails if there are no Kotlin files. */
    fun kotlinFiles(dir: File = root): List<File> =
        dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
            .also { assertTrue("No Kotlin files in $dir", it.isNotEmpty()) }

    /** Gives the path of [file] from [root], with `/` as the separator. */
    fun path(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    /** Gives the lines of [file] that are not comments. A KDoc link to a class does not load the class. */
    fun codeLines(file: File): List<String> =
        file.readLines().filterNot { line -> line.trimStart().let { text -> COMMENT_STARTS.any(text::startsWith) } }

    private val COMMENT_STARTS = listOf("//", "/*", "*")
}

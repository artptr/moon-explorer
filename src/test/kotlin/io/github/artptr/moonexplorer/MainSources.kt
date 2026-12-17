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

    /** Gives all Kotlin files in [dir]. If [recursive] is true, also in its subdirectories. Fails if there are no Kotlin files. */
    fun kotlinFiles(dir: File = root, recursive: Boolean = true): List<File> =
        dir.walkTopDown().maxDepth(if (recursive) Int.MAX_VALUE else 1).filter { it.isFile && it.extension == "kt" }.toList()
            .also { assertTrue("No Kotlin files in $dir", it.isNotEmpty()) }

    /** Gives the path of [file] from [root], with `/` as the separator. */
    fun path(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    /**
     * Gives the lines of [file] without the comments. A KDoc link to a class does not load the class.
     * The function removes the lines of block comments and KDoc, and the end-of-line comments on lines of code.
     */
    fun codeLines(file: File): List<String> =
        file.readLines()
            .filterNot { line -> line.trimStart().let { it.startsWith("*") || it.startsWith("/*") } }
            .map { it.replace(INLINE_COMMENT, "") }

    /**
     * Gives the paths of the files outside the subpackage [packageName] with code that contains [reference]. The function ignores the comments.
     * Refer to [codeLines]. The import boundary tests use this function.
     */
    fun filesUsing(reference: Regex, packageName: String): List<String> {
        val packageDir = packageDir(packageName)
        return kotlinFiles().filterNot { it.startsWith(packageDir) }.filter { file -> codeLines(file).any(reference::containsMatchIn) }.map(::path)
    }

    /** A block comment on one line, or a comment to the end of the line. The `:` before `//` is a URL in a string, for example `https://`. */
    private val INLINE_COMMENT = Regex("""/\*.*?\*/|(?<!:)//.*""")
}

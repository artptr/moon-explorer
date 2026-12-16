package io.github.artptr.moonexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * ADR 0007: the package `settings` uses only the package `cli` and the root package of the plugin.
 * The packages `model`, `ui`, and `run` use `settings`. If `settings` uses one of them, the packages have a dependency cycle.
 * The compiler accepts a cycle. Thus this test reads the source files to find the problem.
 */
class SettingsImportBoundaryTest {

    /** Gradle sets the property `moonExplorer.mainSources`. Without it, the path is relative to the repository root. */
    private val sources = File(System.getProperty("moonExplorer.mainSources") ?: "src/main/kotlin")

    private val settingsPackage = File(sources, "io/github/artptr/moonexplorer/settings")

    @Test
    fun settingsPackageUsesOnlyTheCliPackage() {
        val files = settingsPackage.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("No Kotlin files in $settingsPackage", files.isNotEmpty())
        val violations = files
            .filter { file -> file.readLines().any { PACKAGE_REFERENCE.findAll(it).any { match -> match.groupValues[1] !in ALLOWED } } }
            .map { it.relativeTo(sources).invariantSeparatorsPath }
        assertEquals("These files in the package settings use a package of the plugin other than cli", emptyList<String>(), violations)
    }

    private companion object {
        /** A reference to a subpackage of the plugin. The group is the name of the subpackage. */
        val PACKAGE_REFERENCE = Regex("""\bio\.github\.artptr\.moonexplorer\.([a-z]\w*)\.""")

        /** The subpackages that `settings` can use. */
        val ALLOWED = setOf("cli", "settings")
    }
}

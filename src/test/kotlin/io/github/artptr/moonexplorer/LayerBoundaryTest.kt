package io.github.artptr.moonexplorer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Each package of the plugin uses only the packages in [ALLOWED]. The table includes the root package as [ROOT]. Refer to `docs/architecture.md` and ADR 0007.
 * The compiler accepts a dependency cycle between packages. Thus this test reads the source files to find a use of a package that is not in [ALLOWED].
 * The test ignores comments. A KDoc link to a class does not load the class.
 */
class LayerBoundaryTest {

    @Test
    fun eachPackageHasARuleInTheTable() {
        val packages = MainSources.pluginDir.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }.toSet() + ROOT
        assertEquals("Add a row to ALLOWED for each package, and remove the rows of deleted packages", packages, ALLOWED.keys)
    }

    @Test
    fun eachPackageUsesOnlyTheAllowedPackages() {
        val violations = ALLOWED.flatMap { (name, allowed) ->
            files(name).flatMap { file ->
                MainSources.codeLines(file).flatMap { PACKAGE_REFERENCE.findAll(it) }
                    .map { it.groupValues[1] }
                    .filter { it != name && it !in allowed }
                    .distinct()
                    .map { used -> "${MainSources.path(file)} uses $used" }
            }
        }
        assertEquals("These files use a package that the table ALLOWED does not let them use", emptyList<String>(), violations)
    }

    /** Gives the Kotlin files of the package [name]. The files of the root package are only the files directly in its directory. */
    private fun files(name: String) =
        if (name == ROOT) MainSources.kotlinFiles(MainSources.pluginDir, recursive = false) else MainSources.kotlinFiles(MainSources.packageDir(name))

    private companion object {
        /** The key of the root package `io.github.artptr.moonexplorer` in [ALLOWED]. The root package must not use a subpackage. */
        const val ROOT = "(root)"

        /** A reference to a subpackage of the plugin. The group is the name of the subpackage. */
        val PACKAGE_REFERENCE = Regex("""\bio\.github\.artptr\.moonexplorer\.([a-z]\w*)\.""")

        /**
         * The subpackages that each package can use. All subpackages can use the root package of the plugin.
         * The layers are `ui`, `model`, `settings`, and `cli`. Each layer uses only the layers below it.
         */
        val ALLOWED = mapOf(
            ROOT to setOf(),
            "cli" to setOf(),
            "settings" to setOf("cli"),
            "model" to setOf("cli", "settings"),
            "run" to setOf("cli", "model", "settings"),
            "schema" to setOf("cli", "model"),
            "config" to setOf("model"),
            "javascript" to setOf("run"),
            "json" to setOf("schema"),
            "yaml" to setOf("config"),
            "ui" to setOf("config", "model", "run", "settings"),
        )
    }
}

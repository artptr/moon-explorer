package io.github.artptr.moonexplorer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Each package of the plugin uses only the packages in [ALLOWED]. Refer to `docs/architecture.md` and ADR 0007.
 * The compiler accepts a dependency cycle between packages. Thus this test reads the source files to find a use of a package that is not in [ALLOWED].
 * The test ignores comments. A KDoc link to a class does not load the class.
 */
class LayerBoundaryTest {

    @Test
    fun eachPackageHasARuleInTheTable() {
        val packages = MainSources.pluginDir.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }.toSet()
        assertEquals("Add a row to ALLOWED for each package, and remove the rows of deleted packages", packages, ALLOWED.keys)
    }

    @Test
    fun eachPackageUsesOnlyTheAllowedPackages() {
        val violations = ALLOWED.flatMap { (name, allowed) ->
            MainSources.kotlinFiles(MainSources.packageDir(name)).flatMap { file ->
                MainSources.codeLines(file).flatMap { PACKAGE_REFERENCE.findAll(it) }
                    .map { it.groupValues[1] }
                    .filter { it != name && it !in allowed }
                    .distinct()
                    .map { used -> "${MainSources.path(file)} uses $used" }
            }
        }
        assertEquals("These files use a package that the table ALLOWED does not let them use", emptyList<String>(), violations)
    }

    private companion object {
        /** A reference to a subpackage of the plugin. The group is the name of the subpackage. */
        val PACKAGE_REFERENCE = Regex("""\bio\.github\.artptr\.moonexplorer\.([a-z]\w*)\.""")

        /**
         * The subpackages that each subpackage can use. All packages can use the root package of the plugin.
         * The layers are `ui`, `model`, `settings`, and `cli`. Each layer uses only the layers below it.
         */
        val ALLOWED = mapOf(
            "cli" to setOf(),
            "settings" to setOf("cli"),
            "model" to setOf("cli", "settings"),
            "run" to setOf("cli", "model", "settings"),
            "schema" to setOf("cli", "model"),
            "config" to setOf("model"),
            "json" to setOf("schema"),
            "yaml" to setOf("config"),
            "ui" to setOf("config", "model", "run", "settings"),
        )
    }
}

package io.github.artptr.moonexplorer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rule 2 of ADR 0009: only the package `javascript` uses the classes of the JavaScript plugin. The JavaScript plugin is an optional dependency.
 * If a class in a different package uses a JavaScript class, a `NoClassDefFoundError` occurs when the JavaScript plugin is not active.
 * The tests always load the JavaScript plugin. Thus this test reads the source files to find the problem.
 */
class JavaScriptImportBoundaryTest {

    private val javaScriptPackage = MainSources.packageDir("javascript")

    @Test
    fun onlyTheJavaScriptPackageUsesJavaScriptClasses() {
        val violations = MainSources.kotlinFiles()
            .filterNot { it.startsWith(javaScriptPackage) }
            .filter { file -> file.readLines().any { JAVASCRIPT_REFERENCE.containsMatchIn(it) } }
            .map(MainSources::path)
        assertEquals(
            "These files use the JavaScript plugin or the package javascript outside the package javascript",
            emptyList<String>(),
            violations,
        )
    }

    private companion object {
        /**
         * A reference to a class of the JavaScript plugin or of the JavaScript debugger plugin, or to a class of the package `javascript`.
         * A class of the package `javascript` can load JavaScript classes. Thus a class in a different package must not use it either.
         */
        val JAVASCRIPT_REFERENCE = Regex(
            """\b(?:com\.intellij\.javascript|com\.intellij\.lang\.javascript|com\.jetbrains\.nodejs|com\.jetbrains\.nodeJs|io\.github\.artptr\.moonexplorer\.javascript)\b""",
        )
    }
}

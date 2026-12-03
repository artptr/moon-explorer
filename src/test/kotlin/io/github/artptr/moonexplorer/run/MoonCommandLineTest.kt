package io.github.artptr.moonexplorer.run

import com.intellij.execution.ExecutionException
import com.intellij.openapi.components.service
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.TEST_MOON
import io.github.artptr.moonexplorer.model.loadNoWorkspace
import io.github.artptr.moonexplorer.model.loadRecorded
import io.github.artptr.moonexplorer.model.loadStale
import io.github.artptr.moonexplorer.settings.MoonSettings
import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert

/**
 * Tests of the workspace root and the executable of a run. The directory of the light project is not in a moon workspace.
 * Thus a run that finds the workspace root again gets no workspace.
 */
class MoonCommandLineTest : MoonTasksServiceTestCase() {

    private fun commandLine() = moonCommandLine(project, listOf("run", "web:build"))

    private fun assertNoWorkspace() {
        val e = Assert.assertThrows(ExecutionException::class.java) { commandLine() }
        assertEquals(MoonExplorerBundle.message("run.configuration.error.noWorkspace"), e.message)
    }

    fun testRunUsesTheWorkspaceRootAndTheExecutableOfTheLastLoad() {
        service.loadRecorded()
        val commandLine = commandLine()
        assertEquals(TEST_MOON.toString(), commandLine.exePath)
        assertEquals(TestData.workspaceRoot.toFile(), commandLine.workDirectory)
    }

    fun testRunAfterAFailedRefreshUsesTheLastSuccessfulLoad() {
        service.loadStale()
        assertEquals(TEST_MOON.toString(), commandLine().exePath)
    }

    fun testRunWithoutALoadFindsTheWorkspaceRootAgain() {
        assertNoWorkspace()
    }

    fun testRunAfterNoWorkspaceFindsTheWorkspaceRootAgain() {
        service.loadRecorded()
        service.loadNoWorkspace()
        assertNoWorkspace()
    }

    fun testRunAfterAChangeOfThePathInTheSettingsFindsTheValuesAgain() {
        service.loadRecorded()
        project.service<MoonSettings>().executablePath = "bin/moon"
        assertNoWorkspace()
    }
}

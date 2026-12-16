package io.github.artptr.moonexplorer.run

import com.intellij.execution.ExecutionException
import com.intellij.openapi.components.service
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.TEST_MOON
import io.github.artptr.moonexplorer.model.loadNoWorkspace
import io.github.artptr.moonexplorer.model.loadRecorded
import io.github.artptr.moonexplorer.model.loadStale
import io.github.artptr.moonexplorer.settings.MoonExecutableService
import io.github.artptr.moonexplorer.settings.MoonSettings
import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tests of the workspace root and the executable of a run. The directory of the light project is not in a moon workspace.
 * Thus a run that finds the workspace root again gets no workspace, if the test does not change [MoonExecutableService.projectDirProvider].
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

    fun testRunAfterAChangeOfThePathInTheSettingsFindsMoonWithTheNewPath() {
        service.loadRecorded()
        val executables = project.service<MoonExecutableService>()
        // The test does not restore these hooks. tearDown of MoonTasksServiceTestCase resets MoonTasksService, which resets MoonExecutableService.
        executables.projectDirProvider = { TestData.workspace.toPath() }
        project.service<MoonSettings>().executablePath = "bin/moon"
        val newMoon = Path.of("/new/moon")
        val searches = CopyOnWriteArrayList<Pair<String, Path?>>()
        executables.search = { path, root ->
            searches.add(path to root)
            MoonExecutableSearch(newMoon, emptyList())
        }
        val commandLine = commandLine()
        assertEquals(newMoon.toString(), commandLine.exePath)
        assertEquals(TestData.workspaceRoot.toFile(), commandLine.workDirectory)
        assertEquals(listOf("bin/moon" to TestData.workspaceRoot), searches.toList())
    }
}

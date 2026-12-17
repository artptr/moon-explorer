package io.github.artptr.moonexplorer.run

import com.intellij.execution.ExecutionException
import com.intellij.openapi.components.service
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.TEST_MOON
import io.github.artptr.moonexplorer.model.executables
import io.github.artptr.moonexplorer.model.loadNoWorkspace
import io.github.artptr.moonexplorer.model.loadRecorded
import io.github.artptr.moonexplorer.model.loadStale
import io.github.artptr.moonexplorer.settings.MoonSettings
import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tests of the workspace root and the executable of a run. The loads use the test workspace. Refer to [MoonTasksServiceTestCase].
 * [assertNoWorkspace] removes the IDE project directory before the run. Thus a run that finds the workspace root again gets no workspace,
 * and a run that uses the last load gets the test workspace.
 */
class MoonCommandLineTest : MoonTasksServiceTestCase() {

    private fun commandLine() = moonCommandLine(project, listOf("run", "web:build"))

    private fun assertNoWorkspace() {
        service.executables.projectDirProvider = { null }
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
        project.service<MoonSettings>().executablePath = "bin/moon"
        val newMoon = Path.of("/new/moon")
        val searches = CopyOnWriteArrayList<Pair<String, Path?>>()
        // The test does not restore the search. tearDown of MoonTasksServiceTestCase resets MoonTasksService, which resets MoonExecutableService.
        service.executables.search = { path, root ->
            searches.add(path to root)
            MoonExecutableSearch(newMoon, emptyList())
        }
        val commandLine = commandLine()
        assertEquals(newMoon.toString(), commandLine.exePath)
        assertEquals(TestData.workspaceRoot.toFile(), commandLine.workDirectory)
        assertEquals(listOf("bin/moon" to TestData.workspaceRoot), searches.toList())
    }
}

package io.github.artptr.moonexplorer.ui

import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.TestActionEvent
import io.github.artptr.moonexplorer.cli.CliResult
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.TasksState
import io.github.artptr.moonexplorer.model.isLoading
import io.github.artptr.moonexplorer.model.loadFailed
import io.github.artptr.moonexplorer.model.loadJson
import io.github.artptr.moonexplorer.model.loadNoWorkspace
import io.github.artptr.moonexplorer.model.loadRecorded
import io.github.artptr.moonexplorer.model.loadStale
import io.github.artptr.moonexplorer.model.startEndlessRefresh
import io.github.artptr.moonexplorer.testData.TestData

/** [TasksStateTest][io.github.artptr.moonexplorer.model.TasksStateTest] examines `hasWorkspace` for all states. Thus this test only examines some states. */
class ExecuteMoonTaskActionTest : MoonTasksServiceTestCase() {

    private fun isEnabled(context: DataContext = SimpleDataContext.getProjectContext(project)): Boolean =
        ExecuteMoonTaskAction().updatedPresentation(context).isEnabled

    fun testActionIsEnabledWhenTheTreeIsStale() {
        service.loadStale("bad config")
        assertTrue(isEnabled())
    }

    fun testActionIsEnabledForAWorkspaceWithoutTasks() {
        service.loadJson("""{"projects": [], "options": {}}""")
        assertTrue(isEnabled())
    }

    fun testActionIsDisabledWithoutProject() {
        service.loadRecorded()
        assertFalse(isEnabled(SimpleDataContext.EMPTY_CONTEXT))
    }

    /**
     * The action opens **Run Anything** with `moon `. Thus the action must be available only if [MoonRunAnythingProvider] accepts moon commands.
     * The action is also available during the first load and after a failure. Then the user can run moon commands to repair the workspace.
     */
    fun testActionAgreesWithRunAnythingInEachState() {
        val context = SimpleDataContext.getProjectContext(project)
        val provider = MoonRunAnythingProvider()
        fun assertAvailable(name: String, expected: Boolean) {
            assertEquals("action: $name", expected, isEnabled(context))
            assertEquals("Run Anything: $name", expected, provider.findMatchingValue(context, "moon sync") != null)
        }
        assertEquals(TasksState.Loading(null), service.state.value)
        assertAvailable("first load", true)
        service.loadFailed("bad config")
        assertAvailable("failure", true)
        // loadFailed keeps the failing query. loadStale needs the recorded output for its first load.
        service.queryProjects = { CliResult.Success(TestData.recorded("query-projects.json")) }
        service.loadStale("bad config")
        assertAvailable("stale", true)
        assertTrue(service.startEndlessRefresh().isLoading)
        assertAvailable("refresh", true)
        service.loadNoWorkspace()
        assertAvailable("no workspace", false)
    }

    fun testActionOpensRunAnythingWithTheMoonCommand() {
        service.loadRecorded()
        val texts = mutableListOf<String>()
        val action = ExecuteMoonTaskAction()
        action.showRunAnything = { _, text, _ -> texts += text }
        action.actionPerformed(TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project)))
        assertEquals(listOf("moon "), texts)
    }
}

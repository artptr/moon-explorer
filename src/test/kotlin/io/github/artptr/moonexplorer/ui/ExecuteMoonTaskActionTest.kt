package io.github.artptr.moonexplorer.ui

import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.TestActionEvent
import io.github.artptr.moonexplorer.model.*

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

    fun testActionIsEnabledDuringTheFirstLoadAndWhenTheTreeShowsAnError() {
        assertEquals(TasksState.Loading(null), service.state.value)
        assertTrue(isEnabled())
        service.loadFailed("bad config")
        assertTrue(isEnabled())
    }

    fun testActionIsDisabledWithoutAWorkspace() {
        service.loadNoWorkspace()
        assertFalse(isEnabled())
    }

    /** The action opens **Run Anything** with `moon `. Thus the action must be available only if [MoonRunAnythingProvider] accepts moon commands. */
    fun testActionAgreesWithRunAnythingInEachState() {
        val context = SimpleDataContext.getProjectContext(project)
        val provider = MoonRunAnythingProvider()
        fun assertAgree(name: String) {
            val accepts = provider.findMatchingValue(context, "moon query projects") != null
            assertEquals(name, accepts, isEnabled(context))
        }
        assertEquals(TasksState.Loading(null), service.state.value)
        assertAgree("first load")
        service.loadFailed("bad config")
        assertAgree("failure")
        service.loadNoWorkspace()
        assertAgree("no workspace")
        service.prepareForTests()
        service.loadRecorded()
        assertAgree("loaded")
        service.loadStale("bad config")
        assertAgree("stale")
        assertTrue(service.startEndlessRefresh().isLoading)
        assertAgree("refresh")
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

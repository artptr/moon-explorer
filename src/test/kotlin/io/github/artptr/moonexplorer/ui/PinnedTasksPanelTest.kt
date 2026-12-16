package io.github.artptr.moonexplorer.ui

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.components.service
import com.intellij.testFramework.TestActionEvent
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.model.MoonFailure
import io.github.artptr.moonexplorer.model.TasksState
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import io.github.artptr.moonexplorer.settings.MoonSettings
import io.github.artptr.moonexplorer.settings.TaskCategory
import io.github.artptr.moonexplorer.settings.TaskGrouping
import io.github.artptr.moonexplorer.testData.TestData
import javax.swing.tree.TreePath

class PinnedTasksPanelTest : MoonTasksPanelTestCase() {

    private val settings get() = project.service<MoonSettings>()

    /** Gives true if the registered action [id] is visible in the context menu of the selected nodes. */
    private fun isVisible(id: String): Boolean = panel.contextMenuPresentation(id, project).isEnabledAndVisible

    private fun perform(id: String) {
        val action = ActionManager.getInstance().getAction(id)
        val event = TestActionEvent.createTestEvent(action, panel.panelData(SimpleDataContext.getProjectContext(project)))
        action.update(event)
        assertTrue("$id must be visible", event.presentation.isEnabledAndVisible)
        action.actionPerformed(event)
    }

    private fun pinnedPath(): TreePath? = panel.pinnedPath()

    /** Gives the text of the nodes in the Pinned node. */
    private fun pinnedTexts(): List<String> = pinnedPath()?.let { path ->
        (path.lastPathComponent as PinnedNode).children().toList().map { it.toString() }
    }.orEmpty()

    /** Gives the path of the node of [target] in the Pinned node. The node is a [TaskNode] or an [UnavailableTaskNode]. */
    private fun pinnedChildPath(target: String): TreePath = panel.allPaths().single {
        if (it.parentPath?.lastPathComponent !is PinnedNode) return@single false
        when (val node = it.lastPathComponent) {
            is TaskNode -> node.task.target == target
            is UnavailableTaskNode -> node.target == target
            else -> false
        }
    }

    fun testPinAndUnpinFromTheContextMenu() {
        panel.loadRecorded()
        assertNull(pinnedPath())
        panel.tree.selectionPath = panel.taskPath("web:build")
        assertTrue(isVisible("MoonExplorer.PinTask"))
        assertFalse(isVisible("MoonExplorer.UnpinTask"))

        perform("MoonExplorer.PinTask")
        assertEquals(listOf("web:build"), settings.pinnedTargets)
        assertEquals(listOf("web:build"), pinnedTexts())
        assertEquals(0, panel.tree.getRowForPath(pinnedPath()))

        panel.tree.selectionPath = pinnedChildPath("web:build")
        assertFalse(isVisible("MoonExplorer.PinTask"))
        perform("MoonExplorer.UnpinTask")
        assertEquals(emptyList<String>(), settings.pinnedTargets)
        assertNull("The tree has no Pinned node without pinned tasks", pinnedPath())
    }

    fun testUsualLocationOfAPinnedTaskShowsUnpin() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.tree.selectionPath = panel.taskPath("web:build")
        assertTrue(isVisible("MoonExplorer.UnpinTask"))
        assertFalse(isVisible("MoonExplorer.PinTask"))
    }

    fun testPinAndUnpinMoreThanOneTask() {
        panel.loadRecorded()
        panel.tree.selectionPaths = arrayOf(panel.taskPath("web:build"), panel.taskPath("api:audit"))
        perform("MoonExplorer.PinTask")
        assertEquals(listOf("api:audit", "web:build"), pinnedTexts())

        panel.tree.selectionPaths = arrayOf(pinnedChildPath("api:audit"), pinnedChildPath("web:build"))
        perform("MoonExplorer.UnpinTask")
        assertNull(pinnedPath())
    }

    fun testMixedSelectionShowsPinAndUnpin() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.tree.selectionPaths = arrayOf(panel.taskPath("web:build"), panel.taskPath("api:audit"))
        assertTrue(isVisible("MoonExplorer.PinTask"))
        assertTrue(isVisible("MoonExplorer.UnpinTask"))

        perform("MoonExplorer.PinTask")
        assertEquals("The pin sequence is kept", listOf("web:build", "api:audit"), settings.pinnedTargets)
    }

    fun testPinActionsAreNotVisibleForAProjectNode() {
        panel.loadRecorded()
        panel.tree.selectionPaths = arrayOf(panel.projectPath("web"), panel.taskPath("api:audit"))
        assertNull(panel.treeData(SELECTED_TASK_TARGETS))
        assertFalse(isVisible("MoonExplorer.PinTask"))
        assertFalse(isVisible("MoonExplorer.UnpinTask"))
    }

    fun testTwoNodesOfThePinnedTaskAreOneTask() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.tree.selectionPaths = arrayOf(pinnedChildPath("web:build"), panel.taskPath("web:build"))
        assertEquals(listOf("web:build"), panel.treeData(SELECTED_TASK_TARGETS))
        assertEquals("web:build", panel.selectedTask()?.target)
    }

    fun testPinnedNodeIsAboveTheCategoryNodes() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        for (category in TaskCategory.entries) {
            for (grouping in TaskGrouping.entries) {
                panel.changeCategory(category)
                panel.changeMainGroup(grouping)
                assertEquals("$category, $grouping", 0, panel.tree.getRowForPath(pinnedPath()))
                assertEquals(listOf("web:build"), pinnedTexts())
            }
        }
    }

    fun testPinnedNodeExpandsWhenItShowsForTheFirstTime() {
        panel.loadRecorded()
        panel.tree.selectionPath = panel.taskPath("web:build")
        perform("MoonExplorer.PinTask")
        assertTrue(panel.tree.isExpanded(pinnedPath()))

        panel.tree.collapsePath(pinnedPath())
        panel.tree.selectionPath = panel.taskPath("api:audit")
        perform("MoonExplorer.PinTask")
        assertFalse("The tree keeps the collapsed state", panel.tree.isExpanded(pinnedPath()))
        panel.render(TestData.loadedState(TestData.recordedTasks().copy(projects = TestData.recordedTasks().projects.dropLast(1))))
        assertFalse("A refresh keeps the collapsed state", panel.tree.isExpanded(pinnedPath()))
    }

    fun testPinnedNodeExpandsWhenThePanelOpens() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        assertTrue(panel.tree.isExpanded(pinnedPath()))
    }

    fun testDoubleClickOnAPinnedTaskRunsIt() {
        val ran = mutableListOf<String>()
        panel.runTask = { ran += it.target }
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        assertTrue(panel.onDoubleClick(pinnedChildPath("web:build")))
        assertEquals(listOf("web:build"), ran)
    }

    fun testUnavailablePinnedTaskCannotRunAndCanBeUnpinned() {
        val ran = mutableListOf<String>()
        panel.runTask = { ran += it.target }
        settings.pin(listOf("gone:build"))
        panel.loadRecorded()
        val path = pinnedChildPath("gone:build")
        assertTrue(path.lastPathComponent is UnavailableTaskNode)
        assertFalse(panel.onDoubleClick(path))
        assertEquals(emptyList<String>(), ran)

        panel.tree.selectionPath = path
        assertNull(panel.selectedTask())
        assertFalse(isVisible("MoonExplorer.RunTask"))
        assertFalse(isVisible("MoonExplorer.JumpToSource"))
        assertFalse(isVisible("MoonExplorer.PinTask"))
        perform("MoonExplorer.UnpinTask")
        assertNull(pinnedPath())
    }

    fun testUnavailableTaskIsNotRemovedAndIsAvailableAgain() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.tree.selectionPath = pinnedChildPath("web:build")
        val tasks = TestData.recordedTasks()
        val withoutWeb = tasks.copy(projects = tasks.projects.filter { it.id != "web" })

        panel.render(TestData.loadedState(withoutWeb))
        assertTrue(pinnedChildPath("web:build").lastPathComponent is UnavailableTaskNode)
        assertEquals(listOf("web:build"), settings.pinnedTargets)
        assertEquals("The tree keeps the selection", listOf("web:build"), panel.treeData(SELECTED_TASK_TARGETS))

        panel.render(TestData.loadedState(tasks))
        assertTrue(pinnedChildPath("web:build").lastPathComponent is TaskNode)
        assertEquals("web:build", panel.selectedTask()?.target)
    }

    fun testFailedRefreshKeepsThePinnedTaskAvailable() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.render(TasksState.Stale(TestData.recordedState(), TasksState.MoonFailed(MoonFailure.Error("bad config"))))
        assertTrue(pinnedChildPath("web:build").lastPathComponent is TaskNode)
    }

    fun testChangeMainGroupDoesNotMoveTheSelectionIntoThePinnedNode() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.tree.selectionPath = panel.taskPath("web:build")
        panel.changeMainGroup(TaskGrouping.TASK_NAME)
        val selected = panel.tree.selectionPath!!
        assertEquals("build", selected.parentPath.lastPathComponent.toString())
    }

    fun testChangeMainGroupKeepsTheSelectionInThePinnedNode() {
        settings.pin(listOf("web:build"))
        panel.loadRecorded()
        panel.tree.selectionPath = pinnedChildPath("web:build")
        panel.changeMainGroup(TaskGrouping.TASK_NAME)
        assertTrue(panel.tree.selectionPath!!.parentPath.lastPathComponent is PinnedNode)
    }

    fun testPinnedTasksShowWhenTheWorkspaceHasNoTasks() {
        settings.pin(listOf("web:build"))
        panel.render(TestData.loadedState(WorkspaceTasks(emptyList())))
        assertEquals(MoonTasksPanel.TREE_CARD, panel.visibleCard)
        assertEquals("The tree has only the Pinned node and its child", listOf(pinnedPath(), pinnedChildPath("web:build")), panel.allPaths())
        assertTrue(pinnedChildPath("web:build").lastPathComponent is UnavailableTaskNode)
        assertNull(panel.treeData(SHOWN_TASKS))
        assertFalse("The workspace has no project nodes", panel.canSelectProject())

        panel.tree.selectionPath = pinnedChildPath("web:build")
        perform("MoonExplorer.UnpinTask")
        assertEquals(MoonTasksPanel.MESSAGE_CARD, panel.visibleCard)
        assertEquals(MoonExplorerBundle.message("tasks.message.noTasks"), panel.messageArea.text)
    }

    fun testChangeGroupModeWithoutTasksKeepsThePinnedNode() {
        settings.pin(listOf("web:build"))
        panel.render(TestData.loadedState(WorkspaceTasks(emptyList())))
        panel.changeCategory(TaskCategory.TAG)
        panel.changeMainGroup(TaskGrouping.TASK_NAME)
        assertEquals(MoonTasksPanel.TREE_CARD, panel.visibleCard)
        assertEquals(listOf(pinnedPath(), pinnedChildPath("web:build")), panel.allPaths())
    }

    fun testChangeCategoryWithoutTasksKeepsTheMessage() {
        panel.render(TestData.loadedState(WorkspaceTasks(emptyList())))
        panel.changeCategory(TaskCategory.TAG)
        assertEquals(MoonTasksPanel.MESSAGE_CARD, panel.visibleCard)
    }
}

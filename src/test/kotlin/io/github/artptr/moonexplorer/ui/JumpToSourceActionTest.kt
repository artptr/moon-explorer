package io.github.artptr.moonexplorer.ui

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBList
import io.github.artptr.moonexplorer.model.MoonProject
import io.github.artptr.moonexplorer.model.MoonTask
import io.github.artptr.moonexplorer.model.ProjectSource
import io.github.artptr.moonexplorer.model.SourceFile
import io.github.artptr.moonexplorer.model.TaskConfigs
import io.github.artptr.moonexplorer.model.TasksState
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import io.github.artptr.moonexplorer.model.workspacePath
import io.github.artptr.moonexplorer.testData.TestData
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JLabel

class JumpToSourceActionTest : BasePlatformTestCase() {

    private val state = TestData.recordedState()

    /** The lists that the fake chooser got. Each item contains the labels of the files. */
    private val chooserCalls = mutableListOf<List<String>>()

    private var chosen: ((SourceFile) -> Unit)? = null
    private var chooserFiles: List<SourceFile> = emptyList()

    private val action = JumpToSourceAction().apply {
        showChooser = { _, files, label, _, onChosen ->
            chooserCalls += files.map(label)
            chooserFiles = files
            chosen = onChosen
        }
    }

    override fun tearDown() {
        try {
            FileEditorManagerEx.getInstanceEx(project).closeAllFiles()
        } finally {
            super.tearDown()
        }
    }

    private fun task(target: String) = state.tasks.allTasks.single { it.target == target }

    private fun project(id: String) = state.tasks.projects.single { it.id == id }

    private fun event(task: MoonTask? = null, moonProject: MoonProject? = null, shown: TasksState.Loaded? = state) =
        TestActionEvent.createTestEvent(
            action,
            SimpleDataContext.builder()
                .add(CommonDataKeys.PROJECT, project)
                .add(SHOWN_TASKS, shown)
                .add(SELECTED_TASK, task)
                .add(SELECTED_PROJECT, moonProject)
                .build(),
        )

    private fun isAvailable(task: MoonTask? = null, moonProject: MoonProject? = null, shown: TasksState.Loaded? = state): Boolean =
        event(task, moonProject, shown).also(action::update).presentation.isEnabledAndVisible

    private fun perform(task: MoonTask? = null, moonProject: MoonProject? = null, shown: TasksState.Loaded = state) {
        action.actionPerformed(event(task, moonProject, shown))
        waitForAction()
    }

    /** Waits until the coroutine of the action completes. If the coroutine fails, the test fails with its exception. */
    private fun waitForAction() {
        val job = action.lastJob ?: return
        val failure = AtomicReference<Throwable?>()
        job.invokeOnCompletion(failure::set)
        PlatformTestUtil.waitWithEventsDispatching("The action did not complete", { job.isCompleted }, 10)
        failure.get()?.let { throw AssertionError("The action failed", it) }
    }

    /** Gives the path of the file in the editor from the workspace root, and the line of the caret. */
    private fun openedFileAndLine(): Pair<String, Int> {
        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: error("No file is open")
        return state.workspacePath(editor.virtualFile!!.toNioPath()) to editor.caretModel.logicalPosition.line
    }

    /** Gives the 0-based line of the first line of [path] that starts with [prefix]. */
    private fun lineOf(path: String, prefix: String): Int = TestData.workspaceText(path).lines().indexOfFirst { it.startsWith(prefix) }

    fun testAvailableForATaskAndAProject() {
        assertTrue(isAvailable(task("web:build")))
        assertTrue(isAvailable(task("web:test")))
        assertTrue(isAvailable(moonProject = project("web")))
    }

    fun testNotAvailableWithoutSelectionOrTree() {
        assertFalse(isAvailable())
        assertFalse(isAvailable(task("web:build"), shown = null))
    }

    /** The project of [loadTempProject]. */
    private val tempProject = MoonProject("a", listOf(MoonTask("build", "a:build", null)))

    /**
     * Loads [tempProject] in the directory `apps/a` of a temporary workspace. If [withConfigFile] is true, the directory contains `moon.yml` with [text].
     * The task `build` of the project is in `moon.yml`. Gives the state and the path of `moon.yml`.
     */
    private fun loadTempProject(withConfigFile: Boolean = true, text: String = "tasks:\n"): Pair<TasksState.Loaded, Path> {
        // The JVM deletes the directory when the tests complete.
        val root = FileUtil.createTempDirectory("moon-explorer-test", null, true).toPath()
        VfsRootAccess.allowRootAccess(testRootDisposable, root.toString())
        val file = Files.createDirectories(root.resolve("apps/a")).resolve("moon.yml")
        if (withConfigFile) Files.writeString(file, text)
        val tasks = WorkspaceTasks(listOf(tempProject), listOf(ProjectSource("a", "apps/a")), mapOf("a" to TaskConfigs(ownTasks = setOf("build"))))
        return TestData.loadedState(tasks, root) to file
    }

    fun testNotAvailableForAProjectWithoutConfigFile() {
        val loaded = loadTempProject(withConfigFile = false).first
        assertFalse(isAvailable(moonProject = tempProject, shown = loaded))
        assertFalse(isAvailable(tempProject.tasks.single(), shown = loaded))
    }

    fun testAvailabilityUsesTheFilesOfTheLoad() {
        val (loaded, file) = loadTempProject()
        // The plugin loads the tasks again after this change. Until then, the action uses the files of the last successful load.
        Files.delete(file)
        assertTrue(isAvailable(moonProject = tempProject, shown = loaded))
        perform(moonProject = tempProject, shown = loaded)
        assertNull("The file does not exist. Thus no file opens", FileEditorManager.getInstance(project).selectedTextEditor)
    }

    fun testPathThatIsNowADirectoryOpensNoFile() {
        val (loaded, file) = loadTempProject()
        Files.delete(file)
        Files.createDirectory(file)
        perform(moonProject = tempProject, shown = loaded)
        assertFalse("The action completes without an error", action.lastJob!!.isCancelled)
        assertNull("The path is a directory. Thus no file opens", FileEditorManager.getInstance(project).selectedTextEditor)
    }

    fun testOwnTaskOpensTheProjectConfigFileAtTheTaskLine() {
        perform(task("web:build"))
        assertEquals("apps/web/moon.yml" to lineOf("apps/web/moon.yml", "  build:"), openedFileAndLine())
        assertEmpty(chooserCalls)
    }

    fun testInheritedTaskOpensTheFileOfMoonTasksAtTheTaskLine() {
        perform(task("admin:typecheck"))
        assertEquals(".moon/tasks/frontend.yml" to lineOf(".moon/tasks/frontend.yml", "  typecheck:"), openedFileAndLine())
    }

    fun testRenamedInheritedTaskOpensTheFileOfMoonTasksAtTheGlobalTaskLine() {
        // The project web renames the inherited task typecheck to tsc. The key in frontend.yml is typecheck.
        perform(task("web:tsc"))
        assertEquals(".moon/tasks/frontend.yml" to lineOf(".moon/tasks/frontend.yml", "  typecheck:"), openedFileAndLine())
    }

    fun testProjectOpensTheProjectConfigFileAtTheFirstLine() {
        perform(moonProject = project("web"))
        assertEquals("apps/web/moon.yml" to 0, openedFileAndLine())
    }

    fun testOwnTaskInAFlowMappingOpensTheProjectConfigFileAtTheTaskKey() {
        // The text search does not read a flow mapping. The converter reads it.
        val text = "tasks: {lint: {command: 'x'}, build: {command: 'y'}}\n"
        val loaded = loadTempProject(text = text).first
        perform(tempProject.tasks.single(), shown = loaded)
        assertEquals(text.indexOf("build"), FileEditorManager.getInstance(project).selectedTextEditor!!.caretModel.offset)
    }

    fun testTaskKeyThatIsNotFoundOpensTheFirstLine() {
        // The state tells that the task is in the moon.yml of the project. The file does not contain the key.
        val missing = MoonTask("missing", "web:missing", null)
        val configs = state.tasks.taskConfigs.getValue("web")
        val tasks = state.tasks.copy(taskConfigs = state.tasks.taskConfigs + ("web" to configs.copy(ownTasks = configs.ownTasks + missing.id)))
        val loaded = state.copy(tasks = tasks)
        assertTrue(isAvailable(missing, shown = loaded))
        perform(missing, shown = loaded)
        assertEquals("apps/web/moon.yml" to 0, openedFileAndLine())
    }

    fun testTaskInTwoFilesShowsTheFilesWithTheProjectConfigFileFirst() {
        perform(task("web:lint"))
        assertEquals(listOf(listOf("apps/web/moon.yml", ".moon/tasks/all.yml")), chooserCalls)
        assertNull("No file opens before the user selects a file", FileEditorManager.getInstance(project).selectedTextEditor)

        chosen!!(chooserFiles[1])
        waitForAction()
        assertEquals(".moon/tasks/all.yml" to lineOf(".moon/tasks/all.yml", "  lint:"), openedFileAndLine())
    }

    fun testChooserRendererShowsTheFileTypeIconAndTheLabel() {
        val file = SourceFile(Path.of("/workspace/apps/web/moon.yml"), "lint")
        val component = sourceFileRenderer { "apps/web/moon.yml" }
            .getListCellRendererComponent(JBList(file), file, 0, false, false) as JLabel
        assertEquals("apps/web/moon.yml", component.text)
        val expectedIcon = FileTypeManager.getInstance().getFileTypeByFileName("moon.yml").icon
        assertNotNull(expectedIcon)
        assertSame(expectedIcon, component.icon)
    }

    fun testActionHasTheShortcutsOfJumpToSource() {
        // MoonToolWindowTest makes sure that the action is in the context menu.
        val keymap = KeymapManager.getInstance().activeKeymap
        val shortcuts = keymap.getShortcuts("MoonExplorer.JumpToSource").toList()
        assertNotEmpty(shortcuts)
        assertEquals(keymap.getShortcuts("EditSource").toList(), shortcuts)
    }
}

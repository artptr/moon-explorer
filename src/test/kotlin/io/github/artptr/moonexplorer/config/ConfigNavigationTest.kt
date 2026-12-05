package io.github.artptr.moonexplorer.config

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.PlatformTestUtil
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.SourceFile
import io.github.artptr.moonexplorer.testData.TestData
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference

class ConfigNavigationTest : MoonTasksServiceTestCase() {

    override fun tearDown() {
        try {
            FileEditorManagerEx.getInstanceEx(project).closeAllFiles()
        } finally {
            super.tearDown()
        }
    }

    /** Opens [target] with [openConfigFile] and gives the offset of the caret. If the function fails, the test fails with its exception. */
    private fun open(target: SourceFile): Int {
        // The test runs on the EDT. Thus it dispatches the events until the coroutine completes. The function needs the EDT at its end.
        val job = service.scope.launch { openConfigFile(project, target) }
        val failure = AtomicReference<Throwable?>()
        job.invokeOnCompletion(failure::set)
        PlatformTestUtil.waitWithEventsDispatching("The file did not open", { job.isCompleted }, 10)
        failure.get()?.let { throw AssertionError("openConfigFile failed", it) }
        return FileEditorManager.getInstance(project).selectedTextEditor!!.caretModel.offset
    }

    /** Writes [text] to the file [name] in a temporary directory and gives the path of the file. */
    private fun tempFile(name: String, text: String): Path {
        // The JVM deletes the directory when the tests complete.
        val dir = FileUtil.createTempDirectory("moon-explorer-test", null, true).toPath()
        VfsRootAccess.allowRootAccess(testRootDisposable, dir.toString())
        return Files.writeString(dir.resolve(name), text)
    }

    fun testOpensTheTaskKeyWithTheConverter() {
        val text = TestData.workspaceText("apps/web/moon.yml")
        assertEquals(text.indexOf("\n  lint:") + 3, open(SourceFile(TestData.workspacePath("apps/web/moon.yml"), "lint")))
    }

    fun testOpensATaskKeyInAFlowMappingWithTheConverter() {
        val text = "tasks: {lint: {command: 'x'}, build: {command: 'y'}}\n"
        assertEquals(text.indexOf("build"), open(SourceFile(tempFile("moon.yml", text), "build")))
    }

    fun testFileWithoutConverterUsesTheTextSearch() {
        // No converter reads a text file. The same occurs for a YAML file when the YAML plugin is not active.
        val text = "tasks:\n  lint:\n    command: x\n  build:\n    command: y\n"
        assertEquals(text.indexOf("  build:") + 2, open(SourceFile(tempFile("moon.txt", text), "build")))
    }

    fun testKeyUsesTheChangesThatTheIdeDidNotCommit() {
        val path = tempFile("moon.yml", "tasks:\n  lint:\n    command: x\n  build:\n    command: y\n")
        val document = FileDocumentManager.getInstance().getDocument(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path)!!)!!
        // The PSI of the file is older than the document. The key build is at a different offset in the PSI.
        PsiDocumentManager.getInstance(project).getPsiFile(document)
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(0, "# The tasks of the project.\n") }
        assertTrue(PsiDocumentManager.getInstance(project).isUncommited(document))
        assertEquals(document.text.indexOf("  build:") + 2, open(SourceFile(path, "build")))
    }

    fun testKeyThatIsNotFoundOpensTheFirstLine() {
        assertEquals(0, open(SourceFile(tempFile("moon.yml", "tasks:\n  lint:\n    command: x\n"), "build")))
    }
}

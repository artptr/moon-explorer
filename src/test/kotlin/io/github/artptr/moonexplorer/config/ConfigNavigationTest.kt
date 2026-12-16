package io.github.artptr.moonexplorer.config

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiManager
import com.intellij.lang.LanguageExtensionPoint
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.testFramework.ExtensionTestUtil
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

    fun testYamlFileWithoutConverterUsesTheTextSearch() {
        // Without the YAML plugin, no converter reads YAML. The test removes the converters to get the same result.
        ExtensionTestUtil.maskExtensions(CONVERTER_EP, emptyList(), testRootDisposable)
        val text = "tasks:\n  lint:\n    command: x\n  build:\n    command: y\n"
        val path = tempFile("moon.yml", text)
        val psi = PsiManager.getInstance(project).findFile(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path)!!)!!
        assertFalse(hasConfigConverter(psi))
        assertEquals(text.indexOf("  build:") + 2, open(SourceFile(path, "build")))
    }

    fun testFileInADifferentFormatWithoutConverterOpensTheFirstLine() {
        // The text search finds only YAML keys. Thus the function does not search a file in a different format.
        val text = "tasks:\n  lint:\n    command: x\n  build:\n    command: y\n"
        assertEquals(0, open(SourceFile(tempFile("moon.toml", text), "build")))
    }

    fun testKeyThatTheConverterDoesNotFindOpensTheFirstLine() {
        // The converter reads only the first YAML document. The text search does not examine the file. Thus the editor and the hints show the same keys.
        assertEquals(0, open(SourceFile(tempFile("moon.yml", "tasks: {}\n---\ntasks:\n  build:\n    command: y\n"), "build")))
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

    private companion object {
        val CONVERTER_EP = ExtensionPointName<LanguageExtensionPoint<ConfigConverter>>("io.github.artptr.moonexplorer.configConverter")
    }
}

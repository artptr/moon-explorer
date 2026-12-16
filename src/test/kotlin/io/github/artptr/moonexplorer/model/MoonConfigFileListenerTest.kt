package io.github.artptr.moonexplorer.model

import com.intellij.openapi.application.runWriteAction
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.PlatformTestUtil
import io.github.artptr.moonexplorer.cli.CliResult
import io.github.artptr.moonexplorer.testData.TestData
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

class MoonConfigFileListenerTest : MoonTasksServiceTestCase() {

    private lateinit var dir: Path
    private val calls = AtomicInteger()

    // A short delay makes the tests fast. testManyChangesCauseOneRefresh sets a longer delay.
    private val delay = 50.milliseconds

    override fun setUp() {
        super.setUp()
        // Use the real path. Thus the paths of the VFS and of the service are the same also if the temp directory is a symbolic link.
        dir = FileUtil.createTempDirectory("moon-workspace", null, true).toPath().toRealPath()
        listOf(".moon/workspace.yml", ".moon/tasks/all.yml", ".moon/cache/states/x.json", "apps/web/moon.yml", "README.md", "other/keep.txt").forEach {
            Files.createDirectories(dir.resolve(it).parent)
            Files.writeString(dir.resolve(it), "a: 1\n")
        }
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(dir)!!.also { VfsUtil.markDirtyAndRefresh(false, true, true, it) }
        service.projectDir = { dir }
        val recorded = TestData.recorded("query-projects.json")
        service.queryProjects = {
            calls.incrementAndGet()
            CliResult.Success(recorded)
        }
        service.refreshDelay = delay
        service.refresh()
        service.awaitState(TestData.loadedState(TestData.recordedTasks(), dir))
        calls.set(0)
    }

    private fun file(path: String): VirtualFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(dir.resolve(path))!!

    /** Changes [path] in the IDE through the VFS. */
    private fun changeInIde(path: String) {
        val file = file(path)
        runWriteAction { file.setBinaryContent("b: ${System.nanoTime()}\n".toByteArray()) }
    }

    /** Changes [path] on the disk, as `git checkout` does. Then refreshes the VFS. */
    private fun changeOnDisk(path: String) {
        val file = file(path)
        Files.writeString(dir.resolve(path), "c: ${System.nanoTime()}\n")
        VfsUtil.markDirtyAndRefresh(false, false, false, file)
    }

    /** Waits until the service ran one query. If this does not occur in 3 seconds, or if the service ran more queries, the test fails. */
    private fun awaitOneCall() {
        PlatformTestUtil.waitWithEventsDispatching({ "Expected 1 query, but the service ran ${calls.get()}" }, { calls.get() >= 1 }, 3)
        assertEquals(1, calls.get())
    }

    fun testChangeOfAProjectConfigFileRefreshesInLessThanThreeSeconds() {
        changeInIde("apps/web/moon.yml")
        awaitOneCall()
    }

    fun testChangeFromOutsideTheIdeRefreshes() {
        changeOnDisk(".moon/tasks/all.yml")
        awaitOneCall()
    }

    fun testChangeOfOtherFilesDoesNotRefresh() {
        changeInIde(".moon/cache/states/x.json")
        changeOnDisk(".moon/cache/states/x.json")
        changeInIde("README.md")
        runWriteAction { file("README.md").move(this, file("other")) }
        Thread.sleep(delay.inWholeMilliseconds * 3)
        assertEquals(0, calls.get())
    }

    fun testRenameOfAProjectConfigFileRefreshes() {
        val file = file("apps/web/moon.yml")
        runWriteAction { file.rename(this, "moon.yml.bak") }
        awaitOneCall()
    }

    fun testMoveOfATasksFileRefreshes() {
        val file = file(".moon/tasks/all.yml")
        val target = file("other")
        runWriteAction { file.move(this, target) }
        awaitOneCall()
    }

    fun testDeleteOfAProjectDirectoryRefreshes() {
        // The recorded output has the project web in apps/web. The VFS sends one event for the directory, not for its moon.yml.
        val dir = file("apps/web")
        runWriteAction { dir.delete(this) }
        awaitOneCall()
    }

    fun testRenameOfAParentOfAProjectDirectoryRefreshes() {
        val dir = file("apps")
        runWriteAction { dir.rename(this, "applications") }
        awaitOneCall()
    }

    fun testManyChangesCauseOneRefresh() {
        // The time between the changes is much shorter than this delay. Thus a slow computer does not cause a second refresh.
        val longDelay = 300.milliseconds
        service.refreshDelay = longDelay
        repeat(10) { changeInIde("apps/web/moon.yml") }
        awaitOneCall()
        Thread.sleep(longDelay.inWholeMilliseconds * 2)
        assertEquals(1, calls.get())
    }
}

package io.github.artptr.moonexplorer.settings

import com.intellij.openapi.components.service
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.util.io.FileUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.artptr.moonexplorer.cli.SearchEnvironment
import io.github.artptr.moonexplorer.testData.FAKE_MOON_NAME
import io.github.artptr.moonexplorer.testData.fakeMoonExecutable
import java.nio.file.Path

class MoonExecutableServiceTest : BasePlatformTestCase() {

    private val service get() = project.service<MoonExecutableService>()

    /** An environment without PATH and PROTO_HOME, and with an empty home directory. Thus a moon on this computer is not found. */
    private val env by lazy {
        SearchEnvironment(emptyMap(), FileUtil.createTempDirectory("home", null, true).toPath(), SystemInfo.isWindows)
    }

    /** Makes a workspace with `.moon/workspace.yml`, `node_modules/.bin/moon`, and the subdirectory `apps/web`. */
    private fun workspace(): Path {
        val root = FileUtil.createTempDirectory("workspace", null, true).toPath()
        root.resolve(".moon").toFile().mkdirs()
        root.resolve(".moon/workspace.yml").toFile().writeText("")
        root.resolve("apps/web").toFile().mkdirs()
        fakeMoonExecutable(root.resolve("node_modules/.bin"))
        return root
    }

    fun testCheckUsesTheWorkspaceRootOfTheProjectDirectory() {
        val root = workspace()
        val result = service.check("", root.resolve("apps/web"), env)
        assertEquals(root.toRealPath().resolve("node_modules/.bin/$FAKE_MOON_NAME"), result.search.executable?.toRealPath())
        assertNull("An empty field gives no configured path", result.configured)
    }

    fun testCheckResolvesARelativePathFromTheWorkspaceRoot() {
        val root = workspace()
        val result = service.check("tools/moon", root.resolve("apps/web"), env)
        assertEquals(root.resolve("tools/moon").toRealPathOfParentOrSelf(), result.configured?.toRealPathOfParentOrSelf())
        // The file does not exist. Thus the search continues and finds node_modules/.bin/moon.
        assertEquals(root.toRealPath().resolve("node_modules/.bin/$FAKE_MOON_NAME"), result.search.executable?.toRealPath())
    }

    fun testCheckResolvesTheHomeDirectory() {
        val result = service.check("~/bin/moon", null, env)
        assertEquals(env.userHome.resolve("bin/moon"), result.configured)
    }

    /** The temporary directory can be a symbolic link, for example on macOS. The file can be missing. Thus resolve the workspace root only. */
    private fun Path.toRealPathOfParentOrSelf(): Path = parent.parent.toRealPath().resolve(parent.fileName).resolve(fileName)
}

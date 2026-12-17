package io.github.artptr.moonexplorer.cli

import com.intellij.openapi.util.SystemInfo
import io.github.artptr.moonexplorer.testData.FAKE_MOON_NAME
import io.github.artptr.moonexplorer.testData.fakeMoonExecutable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MoonExecutableLocatorTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val isWindows = SystemInfo.isWindows

    /** The first name that the search examines in each directory on this operating system. */
    private val firstName = if (isWindows) "moon.exe" else "moon"

    private val home by lazy { temp.newFolder("home").toPath() }
    private val workspace by lazy { temp.newFolder("workspace").toPath() }
    private val pathDir by lazy { temp.newFolder("path-bin").toPath() }

    private fun env(vararg values: Pair<String, String>, windows: Boolean = isWindows) =
        SearchEnvironment(mapOf(*values), home, windows)

    @Test
    fun findsNodeModulesWhenMoonIsNotInPath() {
        val moon = fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        val result = MoonExecutableLocator.find(null, workspace, env("PATH" to pathDir.toString()))
        assertEquals(moon, result.executable)
    }

    @Test
    fun settingsPathIsBeforeAllOtherLocations() {
        val configured = fakeMoonExecutable(temp.newFolder("custom").toPath())
        fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        fakeMoonExecutable(home.resolve(".proto/shims"))
        fakeMoonExecutable(pathDir)
        val result = MoonExecutableLocator.find(configured.toString(), workspace, env("PATH" to pathDir.toString()))
        assertEquals(configured, result.executable)
        assertEquals(listOf(configured), result.examined)
    }

    @Test
    fun blankSettingsPathFindsMoonAutomatically() {
        val moon = fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        assertEquals(moon, MoonExecutableLocator.find("  ", workspace, env()).executable)
    }

    @Test
    fun settingsPathThatIsNotAFileGoesToTheNextLocation() {
        val moon = fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        val missing = temp.root.toPath().resolve("missing/moon")
        val result = MoonExecutableLocator.find(missing.toString(), workspace, env())
        assertEquals(moon, result.executable)
        assertEquals(missing, result.examined.first())
    }

    @Test
    fun nodeModulesIsBeforeProto() {
        val moon = fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        fakeMoonExecutable(home.resolve(".proto/shims"))
        assertEquals(moon, MoonExecutableLocator.find(null, workspace, env()).executable)
    }

    @Test
    fun protoShimsIsBeforeProtoBin() {
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        fakeMoonExecutable(home.resolve(".proto/bin"))
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env()).executable)
    }

    @Test
    fun findsProtoBin() {
        val bin = fakeMoonExecutable(home.resolve(".proto/bin"))
        assertEquals(bin, MoonExecutableLocator.find(null, workspace, env()).executable)
    }

    @Test
    fun protoHomeVariableReplacesTheDefaultDirectory() {
        val protoHome = temp.newFolder("proto-home").toPath()
        fakeMoonExecutable(home.resolve(".proto/shims"))
        val moon = fakeMoonExecutable(protoHome.resolve("shims"))
        assertEquals(moon, MoonExecutableLocator.find(null, workspace, env("PROTO_HOME" to protoHome.toString())).executable)
    }

    @Test
    fun protoIsBeforePath() {
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        fakeMoonExecutable(pathDir)
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env("PATH" to pathDir.toString())).executable)
    }

    @Test
    fun findsMoonInPath() {
        val other = temp.newFolder("other").toPath()
        val moon = fakeMoonExecutable(pathDir)
        val path = listOf(other, pathDir).joinToString(File.pathSeparator)
        assertEquals(moon, MoonExecutableLocator.find(null, workspace, env("PATH" to path)).executable)
    }

    @Test
    fun notFoundGivesTheExaminedLocationsInSequence() {
        // Use an absolute path. On Windows, a path such as '/custom/moon' has no drive and is not absolute.
        val custom = temp.root.toPath().resolve("custom/moon")
        val result = MoonExecutableLocator.find(custom.toString(), workspace, env(windows = false))
        assertNull(result.executable)
        val expected = listOf(
            custom,
            workspace.resolve("node_modules/.bin/moon"),
            home.resolve(".proto/shims/moon"),
            home.resolve(".proto/bin/moon"),
        )
        assertEquals(expected, result.examined)
    }

    @Test
    fun withoutWorkspaceSkipsNodeModules() {
        val result = MoonExecutableLocator.find(null, null, env(windows = false))
        assertEquals(listOf(home.resolve(".proto/shims/moon"), home.resolve(".proto/bin/moon")), result.examined)
    }

    @Test
    fun windowsFindsMoonCmdInNodeModules() {
        val cmd = fakeMoonExecutable(workspace.resolve("node_modules/.bin"), "moon.cmd")
        assertEquals(cmd, MoonExecutableLocator.find(null, workspace, env(windows = true)).executable)
    }

    @Test
    fun fileThatIsNotExecutableIsSkipped() {
        assumeFalse("Windows has no executable permission", isWindows)
        val file = fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        file.toFile().setExecutable(false)
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env()).executable)
    }

    @Test
    fun directoryIsSkipped() {
        workspace.resolve("node_modules/.bin/$FAKE_MOON_NAME").toFile().mkdirs()
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env()).executable)
    }

    @Test
    fun tildeInSettingsPathIsTheHomeDirectory() {
        val moon = fakeMoonExecutable(home.resolve("tools"))
        val name = moon.fileName.toString()
        assertEquals(moon, MoonExecutableLocator.find("~/tools/$name", workspace, env()).executable)
    }

    @Test
    fun tildeInProtoHomeIsTheHomeDirectory() {
        val moon = fakeMoonExecutable(home.resolve("custom-proto/shims"))
        assertEquals(moon, MoonExecutableLocator.find(null, workspace, env("PROTO_HOME" to "~/custom-proto")).executable)
    }

    @Test
    fun settingsPathThatIsNotValidGoesToTheNextLocation() {
        val moon = fakeMoonExecutable(workspace.resolve("node_modules/.bin"))
        val result = MoonExecutableLocator.find("bad\u0000path", workspace, env())
        assertEquals(moon, result.executable)
        assertEquals(workspace.resolve("node_modules/.bin/$firstName"), result.examined.first())
    }

    @Test
    fun protoHomeThatIsNotValidUsesTheDefaultDirectory() {
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env("PROTO_HOME" to "bad\u0000path")).executable)
    }

    @Test
    fun toPathDoesNotAcceptAnInvalidPath() {
        assertNull(MoonExecutableLocator.toPath("bad\u0000path", home))
        assertEquals(home, MoonExecutableLocator.toPath("~", home))
        assertEquals(home.resolve("bin/moon"), MoonExecutableLocator.toPath("~/bin/moon", home))
    }

    @Test
    fun windowsPathUsesSemicolons() {
        val other = temp.newFolder("other").toPath()
        val cmd = fakeMoonExecutable(pathDir, "moon.cmd")
        val path = "$other;$pathDir"
        assertEquals(cmd, MoonExecutableLocator.find(null, workspace, env("PATH" to path, windows = true)).executable)
    }

    @Test
    fun windowsSettingsPathWithoutExtensionIsSkipped() {
        // Windows cannot start a file without an extension, for example the shell script node_modules/.bin/moon.
        val script = fakeMoonExecutable(temp.newFolder("scripts").toPath(), "moon")
        val cmd = fakeMoonExecutable(workspace.resolve("node_modules/.bin"), "moon.cmd")
        val result = MoonExecutableLocator.find(script.toString(), workspace, env(windows = true))
        assertEquals(cmd, result.executable)
        assertEquals(script, result.examined.first())
    }

    @Test
    fun windowsSettingsPathWithExeExtensionIsUsed() {
        val exe = fakeMoonExecutable(temp.newFolder("bin").toPath(), "moon.exe")
        assertEquals(exe, MoonExecutableLocator.find(exe.toString(), workspace, env(windows = true)).executable)
    }

    @Test
    fun relativeSettingsPathStartsAtTheWorkspaceRoot() {
        val moon = fakeMoonExecutable(workspace.resolve("tools"))
        val relative = "tools/${moon.fileName}"
        val result = MoonExecutableLocator.find(relative, workspace, env())
        assertEquals(moon, result.executable)
        assertEquals(moon, result.examined.first())
    }

    @Test
    fun relativeSettingsPathWithoutWorkspaceIsSkipped() {
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        val result = MoonExecutableLocator.find("tools/moon", null, env())
        assertEquals(shim, result.executable)
        assertEquals(home.resolve(".proto/shims/$firstName"), result.examined.first())
    }

    @Test
    fun windowsFindsMoonBatInNodeModules() {
        val bat = fakeMoonExecutable(workspace.resolve("node_modules/.bin"), "moon.bat")
        assertEquals(bat, MoonExecutableLocator.find(null, workspace, env(windows = true)).executable)
    }

    @Test
    fun windowsPrefersExeWhenSeveralNamesExist() {
        val bin = workspace.resolve("node_modules/.bin")
        fakeMoonExecutable(bin, "moon.cmd")
        fakeMoonExecutable(bin, "moon.bat")
        val exe = fakeMoonExecutable(bin, "moon.exe")
        assertEquals(exe, MoonExecutableLocator.find(null, workspace, env(windows = true)).executable)
    }

    @Test
    fun blankProtoHomeUsesTheDefaultDirectory() {
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env("PROTO_HOME" to "  ")).executable)
    }

    @Test
    fun relativeProtoHomeUsesTheDefaultDirectory() {
        val shim = fakeMoonExecutable(home.resolve(".proto/shims"))
        assertEquals(shim, MoonExecutableLocator.find(null, workspace, env("PROTO_HOME" to "relative/proto")).executable)
    }

    @Test
    fun pathEntryWithTildeStartsAtTheHomeDirectory() {
        val moon = fakeMoonExecutable(home.resolve("bin"))
        assertEquals(moon, MoonExecutableLocator.find(null, workspace, env("PATH" to "~/bin")).executable)
    }

    @Test
    fun pathIgnoresBlankInvalidAndRelativeEntriesAndTrimsSpaces() {
        val moon = fakeMoonExecutable(pathDir)
        val path = listOf(" ", "bad\u0000path", "relative-bin", " $pathDir ").joinToString(File.pathSeparator)
        assertEquals(moon, MoonExecutableLocator.find(null, workspace, env("PATH" to path)).executable)
    }

    @Test
    fun pathWithOnlyARelativeEntryFindsNothing() {
        assertNull(MoonExecutableLocator.find(null, null, env("PATH" to "relative-bin", windows = false)).executable)
    }

    @Test
    fun windowsPathVariableNameIsNotCaseSensitive() {
        val cmd = fakeMoonExecutable(pathDir, "moon.cmd")
        assertEquals(cmd, MoonExecutableLocator.find(null, workspace, env("Path" to pathDir.toString(), windows = true)).executable)
    }

    @Test
    fun windowsExaminesTheNamesInSequence() {
        val result = MoonExecutableLocator.find(null, workspace, env(windows = true))
        assertNull(result.executable)
        val names = listOf("moon.exe", "moon.cmd", "moon.bat", "moon.com")
        val expected = names.map { workspace.resolve("node_modules/.bin/$it") } +
            names.map { home.resolve(".proto/shims/$it") } +
            names.map { home.resolve(".proto/bin/$it") }
        assertEquals(expected, result.examined)
    }

    @Test
    fun windowsProtoHomeVariableNameIsNotCaseSensitive() {
        val protoHome = temp.newFolder("proto-home").toPath()
        val cmd = fakeMoonExecutable(protoHome.resolve("shims"), "moon.cmd")
        assertEquals(cmd, MoonExecutableLocator.find(null, workspace, env("Proto_Home" to protoHome.toString(), windows = true)).executable)
    }

    @Test
    fun resolveSettingsPathStartsARelativePathAtTheWorkspaceRoot() {
        assertEquals(workspace.resolve("bin/moon"), MoonExecutableLocator.resolveSettingsPath(" bin/moon ", workspace, home))
    }

    @Test
    fun resolveSettingsPathReplacesTheTildeWithTheHomeDirectory() {
        assertEquals(home.resolve("bin/moon"), MoonExecutableLocator.resolveSettingsPath("~/bin/moon", workspace, home))
    }

    @Test
    fun resolveSettingsPathGivesNullForARelativePathWithoutWorkspaceRoot() {
        assertNull(MoonExecutableLocator.resolveSettingsPath("bin/moon", null, home))
    }

    @Test
    fun resolveSettingsPathGivesNullForAnEmptyOrInvalidPath() {
        assertNull(MoonExecutableLocator.resolveSettingsPath("  ", workspace, home))
        assertNull(MoonExecutableLocator.resolveSettingsPath("bad\u0000path", workspace, home))
    }
}

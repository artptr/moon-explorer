package io.github.artptr.moonexplorer.cli

import com.intellij.openapi.util.SystemInfo
import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class MoonWorkspaceLocatorTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val workspace = TestData.workspace.toPath().toAbsolutePath().normalize()

    @Test
    fun findsTheWorkspaceFromItsRoot() {
        assertEquals(workspace, MoonWorkspaceLocator.findWorkspaceRoot(workspace))
    }

    @Test
    fun findsTheWorkspaceFromASubdirectory() {
        assertEquals(workspace, MoonWorkspaceLocator.findWorkspaceRoot(workspace.resolve("apps/web")))
    }

    @Test
    fun givesNullWithoutWorkspace() {
        assertNull(MoonWorkspaceLocator.findWorkspaceRoot(temp.newFolder("project").toPath()))
    }

    @Test
    fun skipsMoonDirectoryWithoutWorkspaceFile() {
        // The moon home directory ~/.moon has no workspace file.
        val home = temp.newFolder("home")
        home.resolve(".moon/bin").mkdirs()
        assertNull(MoonWorkspaceLocator.findWorkspaceRoot(home.resolve("project").toPath()))
    }

    @Test
    fun acceptsOtherWorkspaceFileFormats() {
        val root = temp.newFolder("pkl")
        root.resolve(".moon").mkdirs()
        root.resolve(".moon/workspace.pkl").writeText("")
        assertEquals(root.toPath().toAbsolutePath().normalize(), MoonWorkspaceLocator.findWorkspaceRoot(root.toPath()))
    }

    @Test
    fun configFileHasTheNameOnTheDisk() {
        val dir = temp.newFolder("case").toPath()
        Files.writeString(dir.resolve("Moon.yml"), "")
        // Path.equals compares the names with the case. Thus the found path must have the name on the disk.
        val expected = if (SystemInfo.isFileSystemCaseSensitive) null else "Moon.yml"
        assertEquals(expected, MoonWorkspaceLocator.findConfigFile(dir, MoonWorkspaceLocator.PROJECT_CONFIG)?.fileName?.toString())
    }

    @Test
    fun configFileWithTheSameCaseHasPriority() {
        val dir = temp.newFolder("both").toPath()
        Files.writeString(dir.resolve("Moon.yml"), "")
        Files.writeString(dir.resolve("moon.yml"), "")
        // Only a volume that does not ignore the case can contain the two files. The test examines the volume, not the operating system.
        assumeTrue("The volume ignores the case of names", Files.list(dir).use { it.count() } == 2L)
        assertEquals("moon.yml", MoonWorkspaceLocator.findConfigFile(dir, MoonWorkspaceLocator.PROJECT_CONFIG)?.fileName?.toString())
    }
}

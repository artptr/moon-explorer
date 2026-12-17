package io.github.artptr.moonexplorer.config

import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

class TaskKeyTextSearchTest {

    @Test
    fun onlyYamlFilesAreYamlFiles() {
        assertTrue(isYamlFile(Path.of("moon.yml")))
        assertTrue(isYamlFile(Path.of(".moon/tasks/all.YAML")))
        assertFalse(isYamlFile(Path.of("moon.json")))
        assertFalse(isYamlFile(Path.of("yml")))
    }

    @Test
    fun keyOffsetInTheRecordedWorkspace() {
        val web = TestData.workspaceText("apps/web/moon.yml")
        assertEquals(web.indexOf("\n  build:") + 3, findTaskKeyOffset(web, "build"))
        assertEquals(web.indexOf("\n  lint:") + 3, findTaskKeyOffset(web, "lint"))
        val frontend = TestData.workspaceText(".moon/tasks/frontend.yml")
        assertEquals(frontend.indexOf("\n  test:") + 3, findTaskKeyOffset(frontend, "test"))
    }

    @Test
    fun keyOffsetIsTheStartOfTheKey() {
        val text = "language: 'ts'\ntasks:\n    build:\n      command: 'x'\n    test:\n      command: 'y'\n"
        assertEquals(text.indexOf("test:"), findTaskKeyOffset(text, "test"))
    }

    @Test
    fun quotedKeysAreFound() {
        val text = "tasks:\n  'build':\n    command: a\n  \"test\" :\n    command: b\n  'it''s':\n    command: c\n"
        assertEquals(text.indexOf("'build'"), findTaskKeyOffset(text, "build"))
        assertEquals(text.indexOf("\"test\""), findTaskKeyOffset(text, "test"))
        assertEquals(text.indexOf("'it''s'"), findTaskKeyOffset(text, "it's"))
    }

    @Test
    fun nestedKeysWithTheSameNameAreIgnored() {
        val text = "tasks:\n  dev:\n    options:\n      build: true\n  build:\n    command: a\n"
        assertEquals(text.indexOf("  build:\n    command") + 2, findTaskKeyOffset(text, "build"))
        assertNull(findTaskKeyOffset(text, "options"))
    }

    @Test
    fun keysOutsideTheTasksKeyAreIgnored() {
        val text = "build:\n  command: a\ntasks:\n  test:\n    command: b\nother:\n  build:\n    command: c\n"
        assertNull(findTaskKeyOffset(text, "build"))
        assertEquals(text.indexOf("test:"), findTaskKeyOffset(text, "test"))
    }

    @Test
    fun nestedTasksKeyIsNotTheTopLevelKey() {
        val text = "workspace:\n  tasks:\n    build:\n      command: a\n"
        assertNull(findTaskKeyOffset(text, "build"))
    }

    @Test
    fun commentsBlankLinesAndCrLfAreIgnored() {
        val text = "# Tasks\r\ntasks: # all tasks\r\n\r\n# A comment at column 0\r\n  # build: in a comment\r\n  lint:\r\n    command: a\r\n  build:\r\n"
        assertEquals(text.indexOf("  build:\r\n") + 2, findTaskKeyOffset(text, "build"))
    }

    @Test
    fun keyIsNotFoundInOtherText() {
        assertNull(findTaskKeyOffset("", "build"))
        assertNull(findTaskKeyOffset("tasks:", "build"))
        assertNull(findTaskKeyOffset("tasks: {}\nbuild:\n", "build"))
        assertNull(findTaskKeyOffset("tasks:\n  build-all:\n  prebuild:\n", "build"))
    }
}

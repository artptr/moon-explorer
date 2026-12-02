package io.github.artptr.moonexplorer.testData

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

/** Does the checks of [RecordedOutputTest] for the output of the newest moon version in `moon/`. */
class TestDataTest : RecordedOutputTest(TestData::recorded) {

    /** The `Moon output` workflow records the output with a newer moon version. Thus the test compares the recorded version with the version in `workspace/package.json`. */
    @Test
    fun recordedWithMoonVersionOfWorkspace() {
        val packageJson = JsonParser.parseString(TestData.workspace.resolve("package.json").readText()).asJsonObject
        val version = packageJson.getAsJsonObject("devDependencies").get("@moonrepo/cli").asString
        assertEquals("moon $version", TestData.recorded("moon-version.txt").trim())
    }
}

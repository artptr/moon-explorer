package io.github.artptr.moonexplorer.testData

import io.github.artptr.moonexplorer.model.QueryProjectsParser
import io.github.artptr.moonexplorer.model.TaskGraph
import io.github.artptr.moonexplorer.model.TaskGraphParser
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import io.github.artptr.moonexplorer.schema.MoonSchema
import io.github.artptr.moonexplorer.schema.TemplatesParser
import io.github.artptr.moonexplorer.schema.recordedTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Makes sure that the plugin operates with the minimum moon version, which is in `moon-minimum/moon-version.txt`.
 * The plugin must get the same data from the output of the minimum moon version as from the output of the newest moon version.
 * If a test fails after a change to the plugin, the change uses data that only a newer moon version gives. Refer to `docs/development.md`.
 */
class MinimumMoonVersionTest : RecordedOutputTest(TestData::recordedMinimum) {

    private val minimumVersion = TestData.recordedMinimum("moon-version.txt").trim()

    /**
     * The fields of the task options `merge*` that the minimum moon version knows, for example `args` for the task option `mergeArgs`.
     * Newer moon versions add task options, for example `mergeChecks` and `mergeTags`. The minimum version cannot give these merge strategies.
     */
    private val minimumMergeFields: Set<String> = projects
        .flatMap { it.getAsJsonObject("tasks")?.entrySet().orEmpty() }
        .flatMap { (_, task) -> task.asJsonObject.getAsJsonObject("options")?.keySet().orEmpty() }
        .filter { it.length > MERGE.length && it.startsWith(MERGE) }
        .mapTo(HashSet()) { it.removePrefix(MERGE).replaceFirstChar(Char::lowercase) }

    /** Removes the merge strategies of the fields that the minimum moon version does not know. */
    private fun Map<String, Map<String, String>>.knownToMinimum(): Map<String, Map<String, String>> =
        mapValues { (_, strategies) -> strategies.filterKeys { it in minimumMergeFields } }.filterValues { it.isNotEmpty() }

    private fun WorkspaceTasks.knownToMinimum() =
        copy(taskConfigs = taskConfigs.mapValues { (_, configs) -> configs.copy(mergeStrategies = configs.mergeStrategies.knownToMinimum()) })

    private fun TaskGraph?.knownToMinimum() = this?.copy(mergeStrategies = mergeStrategies.knownToMinimum())

    @Test
    fun minimumVersionKnowsTheMergeOptions() {
        assertTrue(minimumMergeFields.containsAll(listOf("args", "deps", "env", "inputs", "outputs", "toolchains")))
    }

    @Test
    fun sameProjectsAndTasks() {
        // The comparison includes the task inheritance: the layers, the settings in workspace.inheritedTasks, and the merge strategies.
        assertEquals(
            QueryProjectsParser.parse(TestData.recorded("query-projects.json")).knownToMinimum(),
            QueryProjectsParser.parse(TestData.recordedMinimum("query-projects.json")).knownToMinimum(),
        )
    }

    @Test
    fun sameTaskGraph() {
        val expected = TaskGraphParser.parse(TestData.recorded("task-graph.json")).knownToMinimum()
        assertTrue(expected!!.dependents.isNotEmpty())
        assertEquals(expected, TaskGraphParser.parse(TestData.recordedMinimum("task-graph.json")).knownToMinimum())
    }

    @Test
    fun sameTemplates() {
        fun templates(recorded: (String) -> String): List<String> =
            TemplatesParser.parse(recordedTemplates(TestData.workspaceRoot, recorded)).map { it.toString() }.sorted()
        val expected = templates(TestData::recorded)
        assertTrue(expected.isNotEmpty())
        assertEquals(expected, templates(TestData::recordedMinimum))
    }

    @Test
    fun sameSchemaFiles() {
        fun schemaFiles(dir: File): Set<String> = File(dir, "schemas").list().orEmpty().toSortedSet()
        val expected = schemaFiles(TestData.moon)
        // The plugin gives a schema for each file of MoonSchema.
        assertTrue(expected.containsAll(MoonSchema.entries.map { it.fileName }))
        assertEquals("$minimumVersion must write the same schema files", expected, schemaFiles(TestData.moonMinimum))
    }

    /** Users read the minimum version in `README.md`. Thus `README.md` must give the version of the recorded output. */
    @Test
    fun readmeGivesMinimumVersion() {
        // Gradle sets the property moonExplorer.readme. Without it, the path is relative to the repository root.
        val readme = File(System.getProperty("moonExplorer.readme") ?: "README.md").readText()
        assertTrue("README.md must contain \"tested with $minimumVersion and later\"", "tested with $minimumVersion and later" in readme)
    }

    private companion object {
        const val MERGE = "merge"
    }
}

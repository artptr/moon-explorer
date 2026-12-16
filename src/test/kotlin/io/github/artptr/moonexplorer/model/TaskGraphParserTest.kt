package io.github.artptr.moonexplorer.model

import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TaskGraphParserTest {

    private val recorded = TestData.recordedTaskGraph()

    @Test
    fun givesTheDirectDependentsOfATarget() {
        assertEquals(setOf("ui:build", "ui:generate-icons"), recorded.dependents["ui:lint"])
        assertEquals(setOf("web:build"), recorded.dependents["web:tsc"])
    }

    @Test
    fun targetWithoutDependentsIsNotInTheMap() {
        assertFalse("web:preview" in recorded.dependents)
    }

    @Test
    fun givesTheMergeStrategiesThatAreNotAppend() {
        assertEquals(mapOf("args" to "prepend", "deps" to "replace"), recorded.mergeStrategies["web:lint"])
        assertFalse("ui:lint" in recorded.mergeStrategies)
    }

    @Test
    fun outputWithoutDataGivesNull() {
        assertNull(TaskGraphParser.parse("{}"))
        assertNull(TaskGraphParser.parse("[]"))
    }

    /** moon versions before 2.2 write the tasks in `graph.nodes`, not in `data`. */
    @Test
    fun readsTasksInGraphNodes() {
        val json = """
            {"graph": {
              "nodes": [
                {"target": "a:b", "deps": []},
                {"target": "c:d", "deps": [{"args": [], "env": {}, "target": "a:b"}], "options": {"mergeArgs": "prepend", "mergeDeps": "append"}}
              ],
              "node_holes": [], "edge_property": "directed", "edges": [[1, 0, "required"]]
            }}
        """.trimIndent()
        assertEquals(TaskGraph(mapOf("a:b" to setOf("c:d")), mapOf("c:d" to mapOf("args" to "prepend"))), TaskGraphParser.parse(json))
    }

    /** moon 2.2 and later write numbers in `graph.nodes`. Then the function reads only `data`. */
    @Test
    fun ignoresNumbersInGraphNodes() {
        assertEquals(TaskGraph(), TaskGraphParser.parse("""{"graph": {"nodes": [0, 1], "edges": [[0, 1, "required"]]}}"""))
    }

    @Test(expected = MoonOutputException::class)
    fun outputThatIsNotJsonThrows() {
        TaskGraphParser.parse("not JSON")
    }

    @Test
    fun ignoresValuesThatItDoesNotKnow() {
        val json = """
            {"data": {
              "0": 5,
              "1": {"deps": [{"target": "a:b"}]},
              "2": {"target": "c:d", "deps": "x"},
              "3": {"target": "e:f", "deps": [7, {"other": 1}, {"target": "a:b"}], "options": {"mergeArgs": 1, "merge": "x"}}
            }}
        """.trimIndent()
        assertEquals(TaskGraph(mapOf("a:b" to setOf("e:f"))), TaskGraphParser.parse(json))
    }
}

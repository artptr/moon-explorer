package io.github.artptr.moonexplorer.model

import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The consumers of [lastLoaded], [loadedTasks], [refreshFailure], [hasWorkspace], and [isLoading] only check some states each.
 * This test examines all states.
 */
class TasksStateTest {

    private val loaded = TestData.recordedState()
    private val failure = TasksState.MoonFailed(MoonFailure.Error("bad config"))

    /** The expected values of the properties for [state]. */
    private data class Row(
        val state: TasksState,
        val lastLoaded: TasksState.Loaded?,
        val refreshFailure: TasksState.Failure?,
        val hasWorkspace: Boolean,
        val isLoading: Boolean,
    )

    private val rows: List<Row> = listOf(
        Row(TasksState.Loading(null), lastLoaded = null, refreshFailure = null, hasWorkspace = true, isLoading = true),
        Row(loaded, lastLoaded = loaded, refreshFailure = null, hasWorkspace = true, isLoading = false),
        Row(TasksState.Loading(loaded), lastLoaded = loaded, refreshFailure = null, hasWorkspace = true, isLoading = true),
        Row(TasksState.Stale(loaded, failure), lastLoaded = loaded, refreshFailure = failure, hasWorkspace = true, isLoading = false),
        Row(TasksState.Loading(loaded, failure), lastLoaded = loaded, refreshFailure = failure, hasWorkspace = true, isLoading = true),
        Row(TasksState.NoWorkspace, lastLoaded = null, refreshFailure = null, hasWorkspace = false, isLoading = false),
        Row(failure, lastLoaded = null, refreshFailure = null, hasWorkspace = true, isLoading = false),
        Row(TasksState.InvalidOutput(OutputProblem.NotJson(null)), lastLoaded = null, refreshFailure = null, hasWorkspace = true, isLoading = false),
        Row(TasksState.UnexpectedError, lastLoaded = null, refreshFailure = null, hasWorkspace = true, isLoading = false),
    )

    @Test
    fun propertiesOfEachState() {
        for (row in rows) {
            val state = row.state
            assertEquals("lastLoaded of $state", row.lastLoaded, state.lastLoaded)
            assertEquals("loadedTasks of $state", row.lastLoaded?.tasks, state.loadedTasks)
            assertEquals("refreshFailure of $state", row.refreshFailure, state.refreshFailure)
            assertEquals("hasWorkspace of $state", row.hasWorkspace, state.hasWorkspace)
            assertEquals("isLoading of $state", row.isLoading, state.isLoading)
        }
    }

    /** [TasksState.Loaded] is not a data class. This test makes sure that [equals], [hashCode], and [copy] use all four values. */
    @Test
    fun loadedComparesItsFourValues() {
        val other = TestData.loadedState(loaded.tasks, loaded.root, loaded.taskGraph)
        assertNotSame(loaded, other)
        assertEquals(loaded, other)
        assertEquals(loaded.hashCode(), other.hashCode())
        assertEquals(loaded, loaded.copy())
        assertEquals(loaded.hashCode(), loaded.copy().hashCode())
        val changed = listOf(
            loaded.copy(tasks = WorkspaceTasks(emptyList())),
            loaded.copy(root = loaded.root.resolve("other")),
            loaded.copy(configFiles = ExistingConfigFiles(emptyMap(), emptyMap())),
            loaded.copy(taskGraph = TaskGraph()),
        )
        for (state in changed) assertNotEquals(loaded, state)
        assertTrue(loaded.toString().startsWith("Loaded(tasks="))
    }
}

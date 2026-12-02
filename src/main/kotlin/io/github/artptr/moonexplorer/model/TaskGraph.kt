package io.github.artptr.moonexplorer.model

/**
 * The data from the output of `moon task-graph --json`. This output also contains the internal tasks.
 * [dependents] gives the direct dependents of each target. The dependents are in [ID_ORDER]. A target without dependents is not in the map.
 *
 * [mergeStrategies] gives the merge strategies of each target after the merge. A task with only the value `append` is not in the map.
 */
data class TaskGraph(
    val dependents: Map<String, Set<String>> = emptyMap(),
    val mergeStrategies: Map<String, Map<String, String>> = emptyMap(),
)

/** Reads the JSON output of `moon task-graph --json`. */
object TaskGraphParser {

    /**
     * Reads [json]. Gives null if the output has no object `data` and no array `graph.nodes`. The function ignores values that it does not know.
     * Each task contains its dependencies. Thus the function does not read the edges of the graph library of moon.
     * - moon 2.2 and later write the tasks in the object `data`. Then `graph.nodes` contains only numbers.
     * - Older moon versions write the tasks in the array `graph.nodes`.
     * Throws [MoonOutputException] if the output is not valid JSON.
     */
    fun parse(json: String): TaskGraph? {
        val output = parseMoonJson(json).objectOrNull() ?: return null
        val tasks = output.obj("data")?.entrySet()?.map { it.value }
            ?: output.obj("graph")?.get("nodes")?.arrayOrNull()?.toList()
            ?: return null
        val dependents = HashMap<String, MutableSet<String>>()
        val strategies = HashMap<String, Map<String, String>>()
        for (value in tasks) {
            val task = value.objectOrNull() ?: continue
            val target = task.string("target") ?: continue
            task.get("deps")?.arrayOrNull()?.forEach { dep ->
                val dependency = dep.objectOrNull()?.string("target") ?: return@forEach
                dependents.getOrPut(dependency) { sortedSetOf(ID_ORDER) } += target
            }
            mergeStrategies(task).takeIf { it.isNotEmpty() }?.let { strategies[target] = it }
        }
        return TaskGraph(dependents, strategies)
    }
}

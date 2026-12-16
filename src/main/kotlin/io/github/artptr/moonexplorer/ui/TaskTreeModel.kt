package io.github.artptr.moonexplorer.ui

import com.intellij.icons.AllIcons
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.speedSearch.SpeedSearchUtil
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.MoonIcons
import io.github.artptr.moonexplorer.model.ID_ORDER
import io.github.artptr.moonexplorer.model.MoonProject
import io.github.artptr.moonexplorer.model.MoonTask
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import io.github.artptr.moonexplorer.model.targetProjectId
import io.github.artptr.moonexplorer.settings.TaskCategory
import io.github.artptr.moonexplorer.settings.TaskGrouping
import javax.swing.Icon
import javax.swing.JTree
import javax.swing.tree.DefaultMutableTreeNode

/**
 * Makes the tree nodes for [tasks]. All nodes are in alphabetical order.
 *
 * If [pinned] is not empty, the first node is a [PinnedNode] with a node for each pinned target, in the alphabetical sequence of the targets.
 * [pinned] must contain each target one time. [io.github.artptr.moonexplorer.settings.MoonSettings.pinnedTargets] removes the duplicates.
 * The [PinnedNode] is above the category nodes. A pinned task also stays at its usual location in the tree.
 * If [tasks] does not contain a pinned target, the [PinnedNode] contains an [UnavailableTaskNode] for it.
 *
 * If [category] is not [TaskCategory.NONE], the top nodes are a node for each value of the category.
 * The projects without a value are in the last node, "(none)". The tree always shows a category node, also if it is the only category node.
 * A project with more than one value, for example with two tags, is in each node of its values. Thus the tree can show a task more than one time.
 *
 * [grouping] sets the structure below the root, or below each category node:
 * - [TaskGrouping.PROJECT]: a node for each project. Each project node has a node for each task.
 * - [TaskGrouping.TASK_NAME]: a node for each task name. Each task name node has a node for each task with that name.
 */
fun buildTaskTree(
    tasks: WorkspaceTasks,
    category: TaskCategory = TaskCategory.NONE,
    grouping: TaskGrouping = TaskGrouping.PROJECT,
    pinned: List<String> = emptyList(),
): DefaultMutableTreeNode {
    val root = DefaultMutableTreeNode()
    if (pinned.isNotEmpty()) root.add(pinnedNode(tasks, pinned))
    if (category == TaskCategory.NONE) {
        addGroups(root, tasks.projects, grouping)
    } else {
        // The key null is the node of the projects without a value.
        val projectsByValue = sortedMapOf<String?, MutableList<MoonProject>>(nullsLast(ID_ORDER))
        for (project in tasks.projects) {
            category.valuesFor(project).ifEmpty { listOf(null) }.forEach { projectsByValue.getOrPut(it, ::mutableListOf) += project }
        }
        projectsByValue.forEach { (value, projects) -> root.add(CategoryNode(category, value).also { addGroups(it, projects, grouping) }) }
    }
    return root
}

/**
 * Gives the values of [project] for this category. Each value is in the collection only one time. The collection is empty if the project
 * has no value. [TaskCategory.NONE] has no values. The tree adds the project one time below the node of each value.
 */
private fun TaskCategory.valuesFor(project: MoonProject): Collection<String> = when (this) {
    TaskCategory.NONE -> emptyList()
    TaskCategory.STACK -> listOfNotNull(project.stack)
    TaskCategory.LAYER -> listOfNotNull(project.layer)
    TaskCategory.TAG -> project.tags
}

/** Adds the nodes of [grouping] for [projects] to [parent]. */
private fun addGroups(parent: DefaultMutableTreeNode, projects: List<MoonProject>, grouping: TaskGrouping) {
    when (grouping) {
        TaskGrouping.PROJECT -> projects.forEach { parent.add(projectNode(it)) }

        TaskGrouping.TASK_NAME -> {
            projects.flatMap { it.tasks }
                .groupBy { it.id }
                .toSortedMap(ID_ORDER)
                .forEach { (name, tasksWithName) ->
                    val nameNode = TaskNameNode(name)
                    tasksWithName.forEach { nameNode.add(TaskNode(it, TaskLabel.PROJECT_ID)) }
                    parent.add(nameNode)
                }
        }
    }
}

private fun pinnedNode(tasks: WorkspaceTasks, pinned: List<String>) = PinnedNode().apply {
    pinned.sortedWith(ID_ORDER).forEach { target ->
        add(tasks.tasksByTarget[target]?.let { TaskNode(it, TaskLabel.TARGET) } ?: UnavailableTaskNode(target))
    }
}

private fun projectNode(project: MoonProject) = ProjectNode(project).apply {
    project.tasks.forEach { add(TaskNode(it)) }
}

/**
 * A node of the task tree. [key] identifies the node in its sibling nodes after a refresh of the tree.
 * The renderer shows [icon] and [toString] with [attributes]. If [tooltip] is not null, the tree shows it for the node.
 */
sealed class TaskTreeNode(userObject: Any?, allowsChildren: Boolean = true) : DefaultMutableTreeNode(userObject, allowsChildren) {
    abstract val key: String
    abstract val icon: Icon
    open val attributes: SimpleTextAttributes get() = SimpleTextAttributes.REGULAR_ATTRIBUTES
    open val tooltip: String? get() = null
}

/** The tree node at the top of the tree that contains the pinned tasks. */
class PinnedNode : TaskTreeNode(null) {
    override val key: String = "pinned"
    override val icon: Icon get() = AllIcons.General.Pin
    override fun toString(): String = MoonExplorerBundle.message("tasks.tree.pinned")
}

/**
 * A tree node in the [PinnedNode] for a pinned [target] that is not in the last tasks that the plugin loaded.
 * The node shows the target in gray text. The user cannot run the task, but the user can unpin it.
 * The node has the same key as a [TaskNode] of the target. Thus the tree keeps the selection when the task is available again.
 */
class UnavailableTaskNode(val target: String) : TaskTreeNode(target, false) {
    override val key: String = taskKey(target)
    override val icon: Icon get() = MoonIcons.Moon
    override val attributes: SimpleTextAttributes get() = SimpleTextAttributes.GRAYED_ATTRIBUTES
    override val tooltip: String get() = MoonExplorerBundle.message("tasks.tree.unavailable.tooltip")
    override fun toString(): String = target
}

private fun taskKey(target: String) = "task:$target"

/** A tree node for a project. [toString] gives the project ID. */
class ProjectNode(val project: MoonProject) : TaskTreeNode(project) {
    override val key: String = "project:${project.id}"
    override val icon: Icon get() = AllIcons.Nodes.Module
    override fun toString(): String = project.id
}

/** The name that a [TaskNode] shows. */
enum class TaskLabel {
    /** The task ID, because the parent node gives the project. */
    TASK_ID,

    /** The project ID, because the parent node gives the task name. */
    PROJECT_ID,

    /** The target, for example in the [PinnedNode]. */
    TARGET,
}

/** A tree node for a task. [toString] gives [label], the name that the tree shows. [shows] sets this name. */
class TaskNode(val task: MoonTask, val shows: TaskLabel = TaskLabel.TASK_ID) : TaskTreeNode(task, false) {
    override val key: String = taskKey(task.target)
    override val icon: Icon get() = if (shows == TaskLabel.PROJECT_ID) AllIcons.Nodes.Module else MoonIcons.Moon
    override fun toString(): String = label

    /** The ID of the project of the task. */
    val projectId: String = targetProjectId(task.target)

    /** The name that the node shows. */
    val label: String = when (shows) {
        TaskLabel.TASK_ID -> task.id
        TaskLabel.PROJECT_ID -> projectId
        TaskLabel.TARGET -> task.target
    }
}

/** A tree node for a task name. It contains the tasks with this name in all projects. */
class TaskNameNode(val name: String) : TaskTreeNode(name) {
    override val key: String = "name:$name"
    override val icon: Icon get() = MoonIcons.Moon
    override fun toString(): String = name
}

/**
 * A tree node for a value of [category], for example a `stack` value.
 * [value] is null for the node of the projects without a value. This node shows "(none)" in gray text.
 */
class CategoryNode(val category: TaskCategory, val value: String?) : TaskTreeNode(value) {
    override val key: String = "${category.name.lowercase()}:${value.orEmpty()}"
    override val icon: Icon get() = AllIcons.Nodes.Folder
    override val attributes: SimpleTextAttributes
        get() = if (value == null) SimpleTextAttributes.GRAYED_ATTRIBUTES else SimpleTextAttributes.REGULAR_ATTRIBUTES
    override fun toString(): String = value ?: MoonExplorerBundle.message("tasks.tree.noValue")
}

/** The separator between the name of a task node and its description. */
private const val DESCRIPTION_SEPARATOR = "  "

/**
 * Gives the text that the speed search of the tree examines for [node].
 * For a task node, the text contains the target and the description. The target contains the project ID and the task ID.
 * Thus the search finds `web:build`, and the search for `web` also finds the tasks of the project `web`.
 * The renderer highlights the found text in the text that the node shows. That text does not contain the full target.
 * For other nodes, the text is the text that the node shows.
 */
fun searchText(node: Any?): String = when (node) {
    is TaskNode -> taskSearchText(node.task)
    else -> node?.toString().orEmpty()
}

/** Appends the description of [task] in gray text. The tree and **Search Everywhere** show the description in the same way. */
fun SimpleColoredComponent.appendTaskDescription(task: MoonTask) {
    task.description?.let { append(DESCRIPTION_SEPARATOR + it, SimpleTextAttributes.GRAYED_ATTRIBUTES) }
}

/**
 * Gives the text that the searches examine for [task]: the target and the description.
 * The speed search of the tree and **Search Everywhere** use this text. Thus the two searches find the same tasks.
 */
fun taskSearchText(task: MoonTask): String = task.target + task.description?.let { DESCRIPTION_SEPARATOR + it }.orEmpty()

/**
 * Shows the nodes of the task tree. A task node shows its description in gray text.
 * The renderer highlights the text that the speed search found.
 */
class TaskTreeCellRenderer : ColoredTreeCellRenderer() {

    override fun customizeCellRenderer(
        tree: JTree,
        value: Any?,
        selected: Boolean,
        expanded: Boolean,
        leaf: Boolean,
        row: Int,
        hasFocus: Boolean,
    ) {
        toolTipText = (value as? TaskTreeNode)?.tooltip
        if (value is TaskTreeNode) {
            icon = value.icon
            append(value.toString(), value.attributes)
            (value as? TaskNode)?.task?.let(::appendTaskDescription)
        } else {
            // A node of a different type shows its text. Thus the node is not empty in the tree.
            value?.let { append(it.toString()) }
        }
        // Highlight the found text in all fragments. The search also examines the description.
        SpeedSearchUtil.applySpeedSearchHighlighting(tree, this, false, selected)
    }
}

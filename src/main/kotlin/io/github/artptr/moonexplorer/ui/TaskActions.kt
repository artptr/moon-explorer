package io.github.artptr.moonexplorer.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.components.service
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.model.MoonProject
import io.github.artptr.moonexplorer.model.MoonTask
import io.github.artptr.moonexplorer.model.TasksState
import io.github.artptr.moonexplorer.run.MoonTaskRunner
import io.github.artptr.moonexplorer.settings.MoonSettings

/**
 * The task that the user selected in the tree of the Moon tool window. The value is null if the selection is not one task.
 * The tree can show a task in more than one category node. If the user selects two nodes of the same task, the value is this task.
 */
val SELECTED_TASK: DataKey<MoonTask> = DataKey.create("MoonExplorer.SelectedTask")

/**
 * The tasks that the user selected in the tree of the Moon tool window.
 * The value is null if the selection has less than two tasks, or if a selected node is not a task node. The list contains each task one time.
 */
val SELECTED_TASKS: DataKey<List<MoonTask>> = DataKey.create("MoonExplorer.SelectedTasks")

/**
 * The tasks in the task name nodes that the user selected in the tree of the Moon tool window.
 * Below a category node, the task name node contains only the projects of the category. Thus the value contains only these tasks.
 * The user can select the nodes of one task name in more than one category node. Then the value contains the tasks of all these nodes, each task one time.
 * The value is null if a selected node is not a task name node, or if the selected nodes have different names.
 * The value is also null if the selected nodes have no task nodes.
 */
val SELECTED_TASK_NAME_TASKS: DataKey<List<MoonTask>> = DataKey.create("MoonExplorer.SelectedTaskNameTasks")

/**
 * The project that the user selected in the tree of the Moon tool window. The value is null if the selection is not one project.
 * The tree can show a project in more than one category node. If the user selects two nodes of the same project, the value is this project.
 */
val SELECTED_PROJECT: DataKey<MoonProject> = DataKey.create("MoonExplorer.SelectedProject")

/**
 * The loaded state that the tree of the Moon tool window shows. The value is null if the tool window shows a message,
 * or if the workspace has no tasks and the tree shows only the Pinned node.
 * During a load, the tree shows the old tasks. Thus the value is the state of the old tasks.
 */
val SHOWN_TASKS: DataKey<TasksState.Loaded> = DataKey.create("MoonExplorer.ShownTasks")

/**
 * The targets of the task nodes that the user selected in the tree of the Moon tool window.
 * The list also contains the targets of the pinned tasks that are not available. Each target is in the list one time.
 * The value is null if there is no selection, or if a selected node is not a task node.
 */
val SELECTED_TASK_TARGETS: DataKey<List<String>> = DataKey.create("MoonExplorer.SelectedTaskTargets")

/** The base of the actions for the selection in the tree. The action is visible only if [key] has a value. */
abstract class SelectedDataAction<T : Any>(private val key: DataKey<T>) : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val data = project?.let { applicableData(e, it) }
        e.presentation.isEnabledAndVisible = data != null
        // A task ID can contain '_'. Thus the text has no mnemonic.
        if (data != null) text(data)?.let { e.presentation.setText(it, false) }
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val data = applicableData(e, project) ?: return
        perform(project, data)
    }

    private fun applicableData(e: AnActionEvent, project: Project): T? = e.getData(key)?.takeIf { isApplicable(project, it) }

    /** Gives true if the action operates on [data] in [project]. If not, the action is not visible. */
    protected open fun isApplicable(project: Project, data: T): Boolean = true

    /** Gives the text of the action for [data], or null for the text from the bundle. */
    protected open fun text(data: T): String? = null

    protected abstract fun perform(project: Project, data: T)
}

/** The base of the actions for the selected task. The action is visible only if the user selects one task. */
abstract class SelectedTaskAction : SelectedDataAction<MoonTask>(SELECTED_TASK)

/** Runs the selected task with a temporary run configuration. */
class RunTaskAction : SelectedTaskAction() {

    override fun text(data: MoonTask): String = MoonExplorerBundle.message("action.MoonExplorer.RunTask.textWithTarget", data.target)

    override fun perform(project: Project, data: MoonTask) {
        MoonTaskRunner.run(project, data.target)
    }
}

/**
 * Debugs the selected task with a temporary run configuration. The action uses the configuration that [RunTaskAction] uses.
 * The action is visible only if a program runner can debug a moon run configuration. Refer to [MoonTaskRunner.canDebug].
 */
class DebugTaskAction : SelectedTaskAction() {

    /** Gives true if the IDE can debug a moon task. Tests replace this value with a test function. */
    internal var canDebug: (Project) -> Boolean = MoonTaskRunner::canDebug

    /** Debugs the target. Tests replace this value with a test function, because [MoonTaskRunner.debug] starts moon. */
    internal var debug: (Project, String) -> Unit = MoonTaskRunner::debug

    override fun isApplicable(project: Project, data: MoonTask): Boolean = canDebug(project)

    override fun text(data: MoonTask): String = MoonExplorerBundle.message("action.MoonExplorer.DebugTask.textWithTarget", data.target)

    override fun perform(project: Project, data: MoonTask) = debug(project, data.target)
}

/**
 * Opens the run configuration of the selected task in the configuration dialog.
 * The action uses the configuration that [RunTaskAction] uses.
 * If there is no configuration without the option --affected, the dialog shows a new one. Refer to [MoonTaskRunner.editConfiguration].
 */
class EditTaskSettingsAction : SelectedTaskAction() {

    /** Opens the dialog for the target. Tests replace this value with a test function, because the dialog cannot open in tests. */
    internal var edit: (Project, String) -> Unit = { project, target -> MoonTaskRunner.editConfiguration(project, target) }

    override fun text(data: MoonTask): String =
        MoonExplorerBundle.message("action.MoonExplorer.EditTaskSettings.textWithTarget", data.target)

    override fun perform(project: Project, data: MoonTask) {
        edit(project, data.target)
    }
}

/**
 * The base of the actions that run the tasks in [key] with one moon command. The action is visible only if [key] has a value.
 * The command contains the full list of targets. If [affected] is true, moon runs only the affected tasks.
 * The message [textKey] gives the text of the action. Its parameter is the number of tasks.
 */
abstract class SelectedTasksRunAction(
    key: DataKey<List<MoonTask>>,
    private val affected: Boolean,
    private val textKey: String,
) : SelectedDataAction<List<MoonTask>>(key) {

    /** Runs the targets. Tests replace this value with a test function, because [MoonTaskRunner.run] starts moon. */
    internal var run: (Project, List<String>, Boolean) -> Unit = MoonTaskRunner::run

    /** An empty list has no targets. Then moon has nothing to run. */
    override fun isApplicable(project: Project, data: List<MoonTask>): Boolean = data.isNotEmpty()

    override fun text(data: List<MoonTask>): String = MoonExplorerBundle.message(textKey, data.size)

    override fun perform(project: Project, data: List<MoonTask>) {
        run(project, data.map { it.target }, affected)
    }
}

/** Runs the task of the selected task name nodes in all projects of the nodes. Refer to [SELECTED_TASK_NAME_TASKS]. */
class RunInProjectsAction :
    SelectedTasksRunAction(SELECTED_TASK_NAME_TASKS, affected = false, "action.MoonExplorer.RunInProjects.textWithCount")

/** Runs the task of the selected task name nodes only in the projects of the nodes that the changed files affect. */
class RunAffectedInProjectsAction :
    SelectedTasksRunAction(SELECTED_TASK_NAME_TASKS, affected = true, "action.MoonExplorer.RunAffectedInProjects.textWithCount")

/** Runs the selected tasks with one moon command. */
class RunSelectedTasksAction :
    SelectedTasksRunAction(SELECTED_TASKS, affected = false, "action.MoonExplorer.RunSelectedTasks.textWithCount")

/**
 * Runs [targets] with one moon command, the same as [SelectedTasksRunAction]. If [affected] is true, moon runs only the affected tasks.
 * The gutter of a configuration file uses this action. [text] is the text of the action. The action does not find a mnemonic in [text].
 */
class RunTargetsAction(text: String, internal val targets: List<String>, internal val affected: Boolean) : DumbAwareAction() {

    /** Runs the targets. Tests replace this value with a test function, because [MoonTaskRunner.run] starts moon. */
    internal var run: (Project, List<String>, Boolean) -> Unit = MoonTaskRunner::run

    init {
        // A task ID can contain '_'. Thus the text has no mnemonic.
        templatePresentation.setText(text, false)
        templatePresentation.icon = AllIcons.Actions.Execute
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        run(project, targets, affected)
    }
}

/**
 * The base of the actions that pin and unpin the selected tasks. Refer to [SELECTED_TASK_TARGETS].
 * If [pin] is true, the action is visible only if a selected task is not pinned. If [pin] is false, the action is visible only if a selected task is pinned.
 * The user can select more than one task. Thus the context menu can show the two actions at the same time.
 */
abstract class PinTaskActionBase(private val pin: Boolean) : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = applicableTargets(e) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val targets = applicableTargets(e) ?: return
        val panel = e.getData(TASKS_PANEL) ?: return
        panel.changePinned { if (pin) pin(targets) else unpin(targets) }
    }

    /** Gives the selected targets that the action changes, or null if the action does not change a target. */
    private fun applicableTargets(e: AnActionEvent): List<String>? {
        val project = e.project ?: return null
        if (e.getData(TASKS_PANEL) == null) return null
        val settings = project.service<MoonSettings>()
        return e.getData(SELECTED_TASK_TARGETS)?.filter { settings.isPinned(it) != pin }?.takeIf { it.isNotEmpty() }
    }
}

/** Pins the selected tasks. The tree shows the pinned tasks in the Pinned node at the top. */
class PinTaskAction : PinTaskActionBase(pin = true)

/** Unpins the selected tasks. */
class UnpinTaskAction : PinTaskActionBase(pin = false)

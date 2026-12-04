package io.github.artptr.moonexplorer.ui

import com.intellij.ide.actions.runAnything.RunAnythingManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.components.service
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.model.MoonTasksService
import io.github.artptr.moonexplorer.model.hasWorkspace

/**
 * Opens **Run Anything** with the text `moon `. Then **Run Anything** shows the completion of [MoonRunAnythingProvider].
 * The Gradle plugin uses the same method for its action **Execute Gradle Task**.
 * The action is available in all states except one: the plugin found that the IDE project has no moon workspace ([hasWorkspace]).
 * The moon commands in **Run Anything** use the same rule.
 * Thus the action is also available during the first load, after a failure, and if the workspace has no tasks.
 * Then the list shows no targets, but the user can type other moon commands, for example to repair the workspace.
 */
class ExecuteMoonTaskAction : DumbAwareAction() {

    /** Opens **Run Anything** with the text. Tests replace this value with a test function, because the real function opens a popup. */
    internal var showRunAnything: (Project, String, AnActionEvent) -> Unit = { project, text, e ->
        RunAnythingManager.getInstance(project).show(text, false, e)
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project?.service<MoonTasksService>()?.state?.value?.hasWorkspace == true
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        showRunAnything(project, "${MoonRunAnythingProvider.HELP_COMMAND} ", e)
    }
}

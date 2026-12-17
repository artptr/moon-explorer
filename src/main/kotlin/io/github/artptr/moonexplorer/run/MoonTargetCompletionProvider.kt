package io.github.artptr.moonexplorer.run

import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.openapi.components.service
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.ui.TextFieldWithAutoCompletionListProvider
import io.github.artptr.moonexplorer.MoonIcons
import io.github.artptr.moonexplorer.model.ID_ORDER
import io.github.artptr.moonexplorer.model.MoonTask
import io.github.artptr.moonexplorer.model.MoonTasksService
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import io.github.artptr.moonexplorer.model.loadedTasks
import javax.swing.Icon

/**
 * Completes the task targets in the field **Targets** of the run configuration editor.
 * The items are the tasks that [MoonTasksService] loaded. The provider does not start moon. If no load is complete, the list is empty.
 * The field contains targets with spaces between them. The platform gives the word at the caret as the prefix. Thus the completion replaces only this word.
 */
class MoonTargetCompletionProvider(private val tasks: () -> WorkspaceTasks?) :
    TextFieldWithAutoCompletionListProvider<MoonTask>(emptyList()),
    DumbAware {

    constructor(project: Project) : this({ project.service<MoonTasksService>().state.value.loadedTasks })

    override fun getItems(prefix: String?, cached: Boolean, parameters: CompletionParameters?): Collection<MoonTask> {
        if (prefix == null) return emptyList()
        return tasks()?.allTasks.orEmpty().sortedWith(this)
    }

    public override fun getLookupString(item: MoonTask): String = item.target

    public override fun getTypeText(item: MoonTask): String? = item.description

    override fun getIcon(item: MoonTask): Icon = MoonIcons.Moon

    override fun compare(item1: MoonTask, item2: MoonTask): Int = ID_ORDER.compare(item1.target, item2.target)
}

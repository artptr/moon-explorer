package io.github.artptr.moonexplorer.ui

import com.intellij.openapi.components.service
import com.intellij.psi.PsiElement
import io.github.artptr.moonexplorer.config.configSyntax
import io.github.artptr.moonexplorer.config.hasConfigConverter
import io.github.artptr.moonexplorer.model.MoonTasksService
import io.github.artptr.moonexplorer.model.TaskKeyTargets
import io.github.artptr.moonexplorer.model.configFilePath
import io.github.artptr.moonexplorer.model.lastLoaded

/**
 * Gives the targets of the task key of [element] from the loaded data, or null. The function does not start moon. Refer to [TaskKeyTargets].
 * [element] must be the first leaf of a task key that the converter of the file finds. The hints and the inheritance icons use the same keys.
 *
 * The IDE attaches a gutter icon to a leaf element. Thus only one element of each key gives a value.
 * Call this function in a read action. It does the fast checks first. Then it reads the structure of the file.
 */
internal fun taskKeyTargetsAt(element: PsiElement): TaskKeyTargets? {
    if (element.firstChild != null) return null
    val file = element.containingFile ?: return null
    // The producer gets elements of all files. A file in a language without a converter has no task keys.
    if (!hasConfigConverter(file)) return null
    val state = element.project.service<MoonTasksService>().state.value.lastLoaded ?: return null
    val key = configSyntax(file)?.taskKeyOf(element) ?: return null
    val path = file.originalFile.virtualFile?.configFilePath() ?: return null
    return state.inheritanceIndex.targets(path, key.id)
}

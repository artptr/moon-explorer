package io.github.artptr.moonexplorer.ui

import com.intellij.psi.PsiElement
import io.github.artptr.moonexplorer.config.ConfigInsights
import io.github.artptr.moonexplorer.config.configInsights
import io.github.artptr.moonexplorer.model.TaskKeyTargets

/**
 * Gives the targets of the task key of [element] from the loaded data, or null. The function does not start moon. Refer to [TaskKeyTargets].
 * [element] must be the first leaf of a task key that the converter of the file finds. The hints and the inheritance icons use the same keys.
 *
 * The IDE attaches a gutter icon to a leaf element. Thus only one element of each key gives a value.
 * The function uses the cached insights of the file, the same as the hints. Refer to [ConfigInsights.taskKeyTargets].
 * Thus the converter does not read a file that is not a moon configuration file. Call this function in a read action.
 */
internal fun taskKeyTargetsAt(element: PsiElement): TaskKeyTargets? {
    if (element.firstChild != null) return null
    return configInsights(element.containingFile ?: return null)?.taskKeyTargets(element)
}

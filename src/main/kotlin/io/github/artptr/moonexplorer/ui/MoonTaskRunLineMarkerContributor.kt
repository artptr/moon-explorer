package io.github.artptr.moonexplorer.ui

import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement

/**
 * Shows a run icon in the gutter for each task key in a configuration file of moon, for example `moon.yml` or a file in `.moon/tasks/`.
 * The contributor finds the task keys with the converter of the file. Refer to [taskKeyTargetsAt]. It does not use the classes of a language plugin.
 * The IDE uses a run line marker contributor for one language. Thus register this class in the descriptor file of each format with a converter.
 *
 * The contributor uses only the data that the plugin loaded before. It does not start moon. A task that is not in the loaded data has no icon.
 * After a load, [RunMarkersRefresher] updates the icons.
 */
class MoonTaskRunLineMarkerContributor : RunLineMarkerContributor(), DumbAware {

    override fun getInfo(element: PsiElement): Info? = taskKeyTargetsAt(element)?.let(::taskGutterInfo)
}

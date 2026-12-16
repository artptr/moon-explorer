package io.github.artptr.moonexplorer.model

import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.settings.MoonSettingsListener

/**
 * Loads the tasks again after the settings page saves a change, for example a new executable or a new time limit.
 * `plugin.xml` registers this listener. Thus the package `settings` does not use [MoonTasksService]. Refer to ADR 0007.
 */
class MoonSettingsChangeListener(private val project: Project) : MoonSettingsListener {

    override fun settingsChanged() {
        if (project.isDisposed) return
        project.service<MoonTasksService>().refresh()
    }
}

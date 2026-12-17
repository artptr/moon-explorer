package io.github.artptr.moonexplorer.run

import com.intellij.execution.RunManager
import com.intellij.openapi.project.Project

/** Removes all moon run configurations of [project]. The light project is the same for all tests, thus tests call this in tearDown. */
fun removeMoonConfigurations(project: Project) {
    val runManager = RunManager.getInstance(project)
    runManager.getConfigurationSettingsList(MoonRunConfigurationType.getInstance()).forEach(runManager::removeConfiguration)
}

/** Makes a moon run configuration of [project] with the factory of [MoonRunConfigurationType], and sets its target to [target]. The function does not save it. */
fun moonRunConfiguration(project: Project, target: String): MoonRunConfiguration =
    (MoonRunConfigurationType.getInstance().factory.createTemplateConfiguration(project) as MoonRunConfiguration).also { it.target = target }

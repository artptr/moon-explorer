package io.github.artptr.moonexplorer.run

import com.intellij.execution.Executor
import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.impl.RunDialog
import com.intellij.execution.runners.ProgramRunner
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.MoonExplorerBundle
import org.jdom.Element

/** Makes and runs moon run configurations for the tasks in the tool window. */
object MoonTaskRunner {

    /**
     * Runs [target] with a temporary run configuration.
     * If there is a run configuration for [target], the function uses it.
     */
    fun run(project: Project, target: String) = run(project, listOf(target))

    /**
     * Runs [targets] with one temporary run configuration. If [affected] is true, moon runs only the affected tasks.
     * If there is a run configuration with the same targets and the same [affected] value, the function uses it.
     */
    fun run(project: Project, targets: List<String>, affected: Boolean = false) {
        execute(project, targets, affected, DefaultRunExecutor.getRunExecutorInstance())
    }

    /**
     * Debugs [target] with a temporary run configuration. If there is a run configuration for [target], the function uses it, the same as [run].
     * If no program runner can debug that configuration, the function debugs a copy from [debugConfiguration]. The run manager keeps the configuration without a change.
     * If there is no such copy, the function does nothing. The Debug action is available only if [canDebug] gives true.
     * Tests replace [execute], because [ProgramRunnerUtil.executeConfiguration] starts moon.
     */
    fun debug(
        project: Project,
        target: String,
        execute: (RunnerAndConfigurationSettings, Executor) -> Unit = ProgramRunnerUtil::executeConfiguration,
    ) {
        val settings = findOrCreate(project, listOf(target), affected = false)
        val configuration = debugConfiguration(settings.configuration as MoonRunConfiguration) ?: return
        val debugSettings = if (configuration === settings.configuration) {
            settings
        } else {
            RunManager.getInstance(project).createConfiguration(configuration, settings.factory)
        }
        execute(debugSettings, DefaultDebugExecutor.getDebugExecutorInstance())
    }

    /**
     * Gives true if a program runner can debug the moon run configurations of [project].
     * The function examines the template configuration with [debugConfiguration]. All new moon run configurations have the class of the template.
     * The JavaScript module gives a configuration class that the JavaScript debugger can debug. Refer to [MoonRunConfigurationProvider].
     */
    fun canDebug(project: Project): Boolean {
        val template = RunManager.getInstance(project).getConfigurationTemplate(MoonRunConfigurationType.getInstance().factory)
        return debugConfiguration(template.configuration as MoonRunConfiguration) != null
    }

    /**
     * Gives a configuration with the settings of [configuration] that a program runner can debug, or null.
     * If a program runner can debug [configuration], the function gives [configuration].
     * Else the function makes a copy with the first [MoonRunConfigurationProvider]. The IDE makes a configuration from the template, and it keeps the template.
     * Thus a configuration from the time before the JavaScript plugin loaded has the class without the Debug function until the IDE restarts.
     */
    internal fun debugConfiguration(configuration: MoonRunConfiguration): MoonRunConfiguration? {
        if (canDebug(configuration)) return configuration
        val provider = MoonRunConfigurationProvider.EP_NAME.extensionList.firstOrNull() ?: return null
        val factory = configuration.factory ?: return null
        val copy = provider.create(configuration.project, factory, configuration.name)
        if (copy.javaClass == configuration.javaClass) return null
        val element = Element("configuration")
        configuration.writeExternal(element)
        copy.readExternal(element)
        return copy.takeIf(::canDebug)
    }

    private fun canDebug(configuration: RunConfiguration): Boolean = ProgramRunner.getRunner(DefaultDebugExecutor.EXECUTOR_ID, configuration) != null

    private fun execute(project: Project, targets: List<String>, affected: Boolean, executor: Executor) {
        ProgramRunnerUtil.executeConfiguration(findOrCreate(project, targets, affected), executor)
    }

    /**
     * Opens the run configuration of [target] in the configuration dialog with [edit]. Call this function on the EDT.
     * The function uses only a configuration without the option --affected, the same as [run] for one target.
     * Thus the dialog shows the configuration that the next run of [target] uses.
     * If there is no configuration for [target] without the option --affected, the dialog shows a new configuration.
     * If the user clicks OK, the function saves the configuration and selects it. A temporary configuration becomes a saved configuration.
     * If the user clicks Cancel, the function does not add a configuration.
     * Tests replace [edit] with a test function, because [RunDialog] shows a dialog.
     */
    fun editConfiguration(
        project: Project,
        target: String,
        edit: (Project, RunnerAndConfigurationSettings, String) -> Boolean = RunDialog::editConfiguration,
    ) {
        val runManager = RunManager.getInstance(project)
        val targets = listOf(target)
        val existing = find(project, targets, affected = false)
        val settings = existing ?: create(runManager, targets, affected = false)
        if (!edit(project, settings, MoonExplorerBundle.message("run.configuration.edit.title"))) return
        when {
            existing == null -> runManager.addConfiguration(settings)
            settings.isTemporary -> runManager.makeStable(settings)
        }
        runManager.selectedConfiguration = settings
    }

    /**
     * Gives the run configuration for [targets] and [affected], or null.
     * The function uses a configuration only if it has the same targets in the same sequence and the same [affected] value.
     * The function does not compare the arguments, the force option, or the environment variables.
     * If more than one configuration has the same targets and the same [affected] value,
     * the function gives a saved configuration, not a temporary configuration.
     * If there is more than one saved configuration, the function gives the first saved configuration in the list.
     */
    internal fun find(project: Project, targets: List<String>, affected: Boolean): RunnerAndConfigurationSettings? =
        RunManager.getInstance(project).getConfigurationSettingsList(MoonRunConfigurationType.getInstance())
            .filter {
                val configuration = it.configuration
                configuration is MoonRunConfiguration && configuration.runs(targets, affected)
            }
            .let { found -> found.firstOrNull { !it.isTemporary } ?: found.firstOrNull() }

    /**
     * Gives the run configuration for [targets] and [affected] from [find], or makes a new temporary one. The function also selects it.
     * Thus a run from the tree uses the arguments, the force option, and the environment variables of a saved configuration.
     */
    internal fun findOrCreate(project: Project, targets: List<String>, affected: Boolean): RunnerAndConfigurationSettings {
        val runManager = RunManager.getInstance(project)
        val settings = find(project, targets, affected)
            ?: create(runManager, targets, affected).also(runManager::setTemporaryConfiguration)
        runManager.selectedConfiguration = settings
        return settings
    }

    /** Makes a new run configuration for [targets] and [affected]. The function does not add it to the run manager. */
    private fun create(runManager: RunManager, targets: List<String>, affected: Boolean): RunnerAndConfigurationSettings {
        val factory = MoonRunConfigurationType.getInstance().factory
        // setUp gives the name of the configuration.
        val settings = runManager.createConfiguration("", factory)
        (settings.configuration as MoonRunConfiguration).setUp(targets, affected)
        return settings
    }
}

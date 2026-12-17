package io.github.artptr.moonexplorer.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.configuration.EnvironmentVariablesData
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.configurations.LocatableConfigurationBase
import com.intellij.execution.configurations.LocatableRunConfigurationOptions
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.configurations.RuntimeConfigurationWarning
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.components.service
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.util.execution.ParametersListUtil
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.model.MoonTasksService
import io.github.artptr.moonexplorer.model.WorkspaceTasks
import io.github.artptr.moonexplorer.model.loadedTasks
import io.github.artptr.moonexplorer.model.targetProjectId
import io.github.artptr.moonexplorer.model.targetTaskId
import io.github.artptr.moonexplorer.settings.MoonSettings
import java.nio.file.Path

/** The saved values of a moon run configuration. */
class MoonRunConfigurationOptions : LocatableRunConfigurationOptions() {
    var target by string()
    var affected by property(false)
    var arguments by string()
    var force by property(false)
    var envs by map<String, String>()
    var passParentEnvs by property(true)
}

/**
 * A run configuration that runs `moon run <targets> [--affected] [--force] [-- <arguments>]` in the workspace root.
 * The moon process gets the variables of [environmentVariables].
 * An optional module can give a subclass with more functions, for example the Debug action. Refer to [MoonRunConfigurationProvider].
 */
open class MoonRunConfiguration(project: Project, factory: ConfigurationFactory, name: String) :
    LocatableConfigurationBase<MoonRunConfigurationOptions>(project, factory, name) {

    override fun getOptions(): MoonRunConfigurationOptions = super.getOptions() as MoonRunConfigurationOptions

    /** One or more task targets with spaces between them, for example `web:build` or `web:build api:build`. */
    var target: String
        get() = options.target.orEmpty()
        set(value) {
            options.target = value.trim().ifEmpty { null }
        }

    /** The task targets in [target]. The list does not contain empty targets, for example from `""` in [target]. */
    var targets: List<String>
        get() = ParametersListUtil.parse(target).filter { it.isNotBlank() }
        set(value) {
            target = ParametersListUtil.join(value)
        }

    /** If true, moon runs only the tasks that the changed files affect. */
    var affected: Boolean
        get() = options.affected
        set(value) {
            options.affected = value
        }

    /** The arguments for the task command, for example `src/app.test.ts`. The command has them after `--`. */
    var arguments: String
        get() = options.arguments.orEmpty()
        set(value) {
            options.arguments = value.trim().ifEmpty { null }
        }

    /** If true, moon does not use the cache. Thus moon runs a task again also if its inputs did not change. */
    var force: Boolean
        get() = options.force
        set(value) {
            options.force = value
        }

    /** The environment variables of the moon process, and the option to include the system environment variables. */
    var environmentVariables: EnvironmentVariablesData
        get() = EnvironmentVariablesData.create(options.envs, options.passParentEnvs)
        set(value) {
            options.envs = LinkedHashMap(value.envs)
            options.passParentEnvs = value.isPassParentEnvs
        }

    /** Copies all saved settings of [other] to this configuration. The name does not change. */
    internal fun copySettingsFrom(other: MoonRunConfiguration) = options.copyFrom(other.options)

    override fun suggestedName(): String? = targets.takeIf { it.isNotEmpty() }?.let { configurationName(it, affected) }

    override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> = MoonRunConfigurationEditor(project)

    /**
     * Throws [RuntimeConfigurationError] if the configuration has no target.
     * Throws [RuntimeConfigurationWarning] if the loaded tasks do not contain a target. Refer to [unknownTargets].
     * The function reads only the last state of [MoonTasksService]. It does not start moon. Thus it can run on the EDT.
     */
    override fun checkConfiguration() {
        val targets = targets
        if (targets.isEmpty()) throw RuntimeConfigurationError(MoonExplorerBundle.message("run.configuration.error.noTarget"))
        val tasks = project.service<MoonTasksService>().state.value.loadedTasks ?: return
        val unknown = unknownTargets(targets, tasks)
        if (unknown.isNotEmpty()) {
            throw RuntimeConfigurationWarning(MoonExplorerBundle.message("run.configuration.warning.unknownTargets", unknown.joinToString(" ")))
        }
    }

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState =
        object : CommandLineState(environment) {
            override fun startProcess(): ProcessHandler = startMoonProcess(createCommandLine())
        }

    /**
     * Makes the command line `moon run <targets>` in the workspace root. The command line has the options and the environment variables.
     * If [debug] is true, the command line is for the Debug action. It then has two changes:
     *
     * - If the setting [MoonSettings.debugWithoutCache] is on, the command has the option --force. If moon gets a task from the cache, no process starts and the debugger does not stop.
     * - The environment of the command line contains `NODE_OPTIONS` of the parent environment. Refer to [copyParentNodeOptions].
     *
     * Throws [ExecutionException] with a message for the user if the plugin cannot find the workspace or moon.
     * The function reads the file system. Call this function on a background thread.
     * The platform calls [CommandLineState.startProcess] on a background thread.
     */
    internal fun createCommandLine(debug: Boolean = false): GeneralCommandLine =
        moonCommandLine(project, runArgs(forceOption(debug))).withEnvironmentVariables(debug)

    /** Makes the command line in [workspaceRoot] with the executable from [findExecutable]. Tests give the values. */
    internal fun createCommandLine(workspaceRoot: Path?, debug: Boolean = false, findExecutable: () -> Path?): GeneralCommandLine =
        moonCommandLine(runArgs(forceOption(debug)), workspaceRoot, findExecutable).withEnvironmentVariables(debug)

    /** Gives true if the command has the option --force. */
    private fun forceOption(debug: Boolean): Boolean = force || (debug && project.service<MoonSettings>().debugWithoutCache)

    /**
     * Adds the variables of [environmentVariables]. If the configuration adds the system environment variables,
     * the process also gets the environment of the login shell, the same as the other moon commands. If not, the process gets only the variables of the configuration.
     * If [debug] is true, the function also copies `NODE_OPTIONS` of the parent environment.
     */
    private fun GeneralCommandLine.withEnvironmentVariables(debug: Boolean): GeneralCommandLine = also {
        environmentVariables.configureCommandLine(it, true)
        if (debug) copyParentNodeOptions(it)
    }

    /**
     * Gives the arguments `run <targets> [--affected] [--force] [-- <arguments>]`. The arguments contain --force only if [force] is true.
     * Throws [ExecutionException] with a message for the user if the configuration has no target.
     */
    private fun runArgs(force: Boolean): List<String> {
        val targets = targets
        if (targets.isEmpty()) throw ExecutionException(MoonExplorerBundle.message("run.configuration.error.noTarget"))
        // The option --affected can have a value. Thus moon reads a target after --affected as its value. Put the option after the targets.
        // moon gives all arguments after -- to the task command. Thus put the options of moon before --.
        val taskArgs = ParametersListUtil.parse(arguments)
        return buildList {
            add("run")
            addAll(targets)
            if (affected) add("--affected")
            if (force) add("--force")
            if (taskArgs.isNotEmpty()) {
                add("--")
                addAll(taskArgs)
            }
        }
    }
}

/** The environment variable that contains the options of Node.js. The JavaScript debugger adds its options to this variable. */
internal const val NODE_OPTIONS = "NODE_OPTIONS"

/**
 * Copies `NODE_OPTIONS` of the parent environment to the environment of [commandLine].
 * The JavaScript debugger adds its options to the value of `NODE_OPTIONS` in the environment of the command line.
 * The value in the environment of the command line replaces the value in the parent environment. Without this copy, the process loses the value of the user.
 * The function does not change [commandLine] if its environment contains `NODE_OPTIONS`, or if the process does not get the parent environment.
 */
internal fun copyParentNodeOptions(commandLine: GeneralCommandLine) {
    if (commandLine.parentEnvironmentType == GeneralCommandLine.ParentEnvironmentType.NONE) return
    copyParentNodeOptions(commandLine.environment, commandLine.parentEnvironment)
}

/** Copies `NODE_OPTIONS` from [parentEnvironment] to [environment] if [environment] does not contain it. Tests give the values. */
internal fun copyParentNodeOptions(environment: MutableMap<String, String>, parentEnvironment: Map<String, String>) {
    if (NODE_OPTIONS in environment) return
    parentEnvironment[NODE_OPTIONS]?.let { environment[NODE_OPTIONS] = it }
}

/**
 * Gives the targets in [targets] that [tasks] does not contain, in the sequence of [targets], without duplicates.
 * The function examines only plain targets with the format `<project>:<task>`. It ignores the target scopes of moon,
 * for example `:build` (all projects), `^:build` (dependencies), `~:build` (this project), and `#tag:build` (projects with a tag).
 * It also ignores a target without `:`, and a target with a scoped project alias, for example `@scope/web:build`.
 * moon makes an alias from the name in `package.json`. `moon query projects` gives only the project IDs. A project ID cannot start with `@`.
 * The function cannot find an alias without a scope. Thus a target with such an alias gives a warning.
 */
internal fun unknownTargets(targets: List<String>, tasks: WorkspaceTasks): List<String> =
    targets.filter { isPlainTarget(it) && it !in tasks.tasksByTarget }.distinct()

/** Gives true if [target] has the format `<project>:<task>`, and the project does not start with a scope character of moon or with `@`. */
private fun isPlainTarget(target: String): Boolean {
    val separator = target.lastIndexOf(':')
    return separator > 0 && separator < target.length - 1 && target.first() !in TARGET_SCOPE_CHARS
}

/** The first characters of the target scopes of moon: `^` (dependencies), `~` (this project), and `#` (tag). Also `@`, the start of a scoped project alias. */
private const val TARGET_SCOPE_CHARS = "^~#@"

/**
 * Gives true if this configuration runs [targets] in the same sequence with the same [affected] value.
 * The tool window and the gutter of a configuration file use a saved configuration only if this function gives true.
 * The function does not compare the arguments, the force option, or the environment variables.
 */
internal fun MoonRunConfiguration.runs(targets: List<String>, affected: Boolean): Boolean =
    this.targets == targets && this.affected == affected

/** Sets [targets], [affected], and the name from [configurationName] for a new configuration. */
internal fun MoonRunConfiguration.setUp(targets: List<String>, affected: Boolean) {
    this.targets = targets
    this.affected = affected
    name = configurationName(targets, affected)
}

/**
 * Gives the name of a run configuration for [targets]. For one target, the name is the target, for example `web:build`.
 * If all targets have a project ID and the same task ID, the name contains the task ID and the project IDs, for example `build (web, api)`.
 * If not, the name contains all targets. Thus two configurations with different targets have different names.
 * If [affected] is true, the name shows that moon runs only the affected tasks.
 */
internal fun configurationName(targets: List<String>, affected: Boolean): String {
    val taskIds = targets.map(::targetTaskId).toSet()
    val name = when {
        targets.size == 1 -> targets.single()

        taskIds.size == 1 && targets.all { ':' in it && targetProjectId(it).isNotEmpty() } -> MoonExplorerBundle.message(
            "run.configuration.name.taskInProjects",
            taskIds.single(),
            targets.joinToString(", ", transform = ::targetProjectId),
        )

        else -> targets.joinToString(", ")
    }
    return if (affected) MoonExplorerBundle.message("run.configuration.name.affected", name) else name
}

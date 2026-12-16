package io.github.artptr.moonexplorer.javascript

import com.intellij.execution.DefaultExecutionResult
import com.intellij.execution.ExecutionException
import com.intellij.execution.ExecutionResult
import com.intellij.execution.Executor
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.javascript.debugger.CommandLineDebugConfigurator
import com.intellij.javascript.nodejs.debug.NodeDebugRunConfiguration
import com.intellij.javascript.nodejs.execution.NodeBaseRunProfileState
import com.intellij.javascript.nodejs.interpreter.NodeJsInterpreter
import com.intellij.javascript.nodejs.interpreter.NodeJsInterpreterManager
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.run.MoonRunConfiguration
import io.github.artptr.moonexplorer.run.MoonRunConfigurationProvider
import io.github.artptr.moonexplorer.run.NODE_OPTIONS
import io.github.artptr.moonexplorer.run.startMoonProcess

/**
 * A moon run configuration that the JavaScript debugger can debug. The IDE uses this class only when the JavaScript plugin is active.
 * The program runner of the JavaScript debugger runs each [NodeDebugRunConfiguration] with the Debug executor.
 * It attaches the debugger to each Node.js process that moon starts. Refer to docs/adr/0009-javascript-plugin-optional-dependency.md.
 * The Run executor uses the state of [MoonRunConfiguration] without a change.
 */
class NodeDebugMoonRunConfiguration(project: Project, factory: ConfigurationFactory, name: String) :
    MoonRunConfiguration(project, factory, name),
    NodeDebugRunConfiguration {

    /** The Node.js interpreter of the IDE project. The debugger uses it to start a helper script. If the value is null, the debugger finds a local interpreter. */
    override val interpreter: NodeJsInterpreter?
        get() = NodeJsInterpreterManager.getInstance(project).interpreter

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState =
        if (executor.id == DefaultDebugExecutor.EXECUTOR_ID) MoonNodeDebugState(this, environment) else super.getState(executor, environment)
}

/**
 * The state of a debug session of a moon run configuration. The program runner of the JavaScript debugger calls [startProcess] on a background thread.
 * Then it calls [createExecutionResult] on the EDT.
 */
internal class MoonNodeDebugState(
    private val configuration: MoonRunConfiguration,
    private val environment: ExecutionEnvironment,
) : NodeBaseRunProfileState {

    override fun startProcess(configurator: CommandLineDebugConfigurator?): ProcessHandler =
        startMoonProcess(createCommandLine(configurator) { configuration.createCommandLine(debug = true) })

    override fun createExecutionResult(processHandler: ProcessHandler): ExecutionResult {
        val console = TextConsoleBuilderFactory.getInstance().createBuilder(environment.project).console
        console.attachToProcess(processHandler)
        return DefaultExecutionResult(console, processHandler)
    }

    companion object {
        /**
         * Makes the command line with [create] and gives it to [configurator]. The configurator adds the options of the debugger to `NODE_OPTIONS`.
         * moon is not a Node.js script. Thus the function calls only [CommandLineDebugConfigurator.afterBaseConfiguring].
         * [CommandLineDebugConfigurator.beforeBaseConfiguring] adds `--inspect` to the parameters of the command. moon cannot use this parameter.
         *
         * If the program runner cannot use its debug connector, it gives a configurator that changes only the parameters.
         * Then `NODE_OPTIONS` does not change, and the debugger cannot attach. The function then stops the debug session with an error.
         * Tests give [create], because the command line of the configuration finds moon.
         */
        internal fun createCommandLine(configurator: CommandLineDebugConfigurator?, create: () -> GeneralCommandLine): GeneralCommandLine {
            val commandLine = create()
            if (configurator == null) return commandLine
            val nodeOptions = commandLine.environment[NODE_OPTIONS]
            configurator.afterBaseConfiguring(commandLine)
            if (commandLine.environment[NODE_OPTIONS] == nodeOptions) {
                throw ExecutionException(MoonExplorerBundle.message("run.debug.noDebugConnector"))
            }
            return commandLine
        }
    }
}

/** Makes [NodeDebugMoonRunConfiguration] in place of [MoonRunConfiguration]. `moon-explorer-javascript.xml` registers it. */
class NodeDebugMoonRunConfigurationProvider : MoonRunConfigurationProvider {
    override fun create(project: Project, factory: ConfigurationFactory, name: String): MoonRunConfiguration =
        NodeDebugMoonRunConfiguration(project, factory, name)
}

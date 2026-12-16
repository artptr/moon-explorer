package io.github.artptr.moonexplorer.javascript

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.process.NopProcessHandler
import com.intellij.execution.runners.ExecutionEnvironmentBuilder
import com.intellij.execution.runners.ProgramRunner
import com.intellij.javascript.debugger.CommandLineDebugConfigurator
import com.intellij.javascript.nodejs.debug.NodeDebugRunConfiguration
import com.intellij.javascript.nodejs.execution.NodeBaseRunProfileState
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.artptr.moonexplorer.run.MoonRunConfiguration
import io.github.artptr.moonexplorer.run.MoonRunConfigurationProvider
import io.github.artptr.moonexplorer.run.MoonRunConfigurationType
import io.github.artptr.moonexplorer.run.MoonTaskRunner
import io.github.artptr.moonexplorer.run.removeMoonConfigurations

/** The tests load the JavaScript plugin and the JavaScript debugger plugin. Refer to ADR 0009. */
class NodeDebugMoonRunConfigurationTest : BasePlatformTestCase() {

    override fun tearDown() {
        try {
            removeMoonConfigurations(project)
        } finally {
            super.tearDown()
        }
    }

    private val factory get() = MoonRunConfigurationType.getInstance().factory

    /** Hides the program runners that can debug a moon run configuration. The IDE then operates as without the JavaScript debugger plugin. */
    private fun maskDebugRunners() {
        val configuration = configuration()
        val runners = ProgramRunner.PROGRAM_RUNNER_EP.extensionList.filterNot { it.canRun(DefaultDebugExecutor.EXECUTOR_ID, configuration) }
        ExtensionTestUtil.maskExtensions(ProgramRunner.PROGRAM_RUNNER_EP, runners, testRootDisposable)
    }

    /** Adds a saved configuration of the class [MoonRunConfiguration], the same as a configuration from the time before the JavaScript plugin loaded. */
    private fun addPlainConfiguration(): RunnerAndConfigurationSettings {
        val plain = MoonRunConfiguration(project, factory, "api:start").apply {
            target = "api:start"
            force = true
            arguments = "--port 3000"
        }
        return RunManager.getInstance(project).createConfiguration(plain, factory).also(RunManager.getInstance(project)::addConfiguration)
    }

    private fun debug(target: String): Pair<RunnerAndConfigurationSettings, Executor> {
        var result: Pair<RunnerAndConfigurationSettings, Executor>? = null
        MoonTaskRunner.debug(project, target) { settings, executor -> result = settings to executor }
        return checkNotNull(result)
    }

    private fun configuration(): MoonRunConfiguration =
        (MoonRunConfigurationType.getInstance().factory.createTemplateConfiguration(project) as MoonRunConfiguration)
            .also { it.target = "api:start" }

    fun testFactoryMakesAConfigurationThatTheJavaScriptDebuggerCanDebug() {
        val configuration = configuration()
        assertInstanceOf(configuration, NodeDebugMoonRunConfiguration::class.java)
        assertInstanceOf(configuration, NodeDebugRunConfiguration::class.java)
        assertNotNull(ProgramRunner.getRunner(DefaultDebugExecutor.EXECUTOR_ID, configuration))
        assertTrue(MoonTaskRunner.canDebug(project))
    }

    fun testCloneKeepsTheClass() {
        assertInstanceOf(configuration().clone(), NodeDebugMoonRunConfiguration::class.java)
    }

    fun testDebugExecutorGetsTheNodeStateAndRunExecutorGetsTheUsualState() {
        val configuration = configuration()
        val debug = DefaultDebugExecutor.getDebugExecutorInstance()
        val run = DefaultRunExecutor.getRunExecutorInstance()
        val debugState = configuration.getState(debug, ExecutionEnvironmentBuilder.create(project, debug, configuration).build())
        val runState = configuration.getState(run, ExecutionEnvironmentBuilder.create(project, run, configuration).build())
        assertInstanceOf(debugState, NodeBaseRunProfileState::class.java)
        assertInstanceOf(runState, CommandLineState::class.java)
    }

    fun testConfiguratorChangesTheCommandLineAfterTheConfiguration() {
        val commandLine = GeneralCommandLine("moon", "run", "api:start").withEnvironment("NODE_OPTIONS", "--trace-warnings")
        val configurator = object : CommandLineDebugConfigurator {
            override fun afterBaseConfiguring(commandLine: GeneralCommandLine) {
                commandLine.environment["NODE_OPTIONS"] = commandLine.environment["NODE_OPTIONS"] + " --require debugConnector.js"
            }
        }
        val result = MoonNodeDebugState.createCommandLine(configurator) { commandLine }
        assertSame(commandLine, result)
        assertEquals("--trace-warnings --require debugConnector.js", result.environment["NODE_OPTIONS"])
        assertEquals(listOf("run", "api:start"), result.parametersList.list)
    }

    fun testConfiguratorThatDoesNotChangeNodeOptionsStopsTheSession() {
        val commandLine = GeneralCommandLine("moon", "run", "api:start").withEnvironment("NODE_OPTIONS", "--trace-warnings")
        var before = false
        // The configurator of the --inspect fallback changes only the parameters, in beforeBaseConfiguring.
        val configurator = object : CommandLineDebugConfigurator {
            override fun beforeBaseConfiguring(commandLine: GeneralCommandLine) {
                before = true
                commandLine.addParameter("--inspect-brk=9229")
            }
        }
        assertThrows(ExecutionException::class.java) { MoonNodeDebugState.createCommandLine(configurator) { commandLine } }
        assertFalse(before)
        assertEquals(listOf("run", "api:start"), commandLine.parametersList.list)
    }

    fun testWithoutAConfiguratorTheCommandLineDoesNotChange() {
        val commandLine = GeneralCommandLine("moon", "run", "api:start")
        assertSame(commandLine, MoonNodeDebugState.createCommandLine(null) { commandLine })
        assertEquals(listOf("run", "api:start"), commandLine.parametersList.list)
    }

    fun testExecutionResultHasAConsoleForTheProcess() {
        val configuration = configuration()
        val debug = DefaultDebugExecutor.getDebugExecutorInstance()
        val state = MoonNodeDebugState(configuration, ExecutionEnvironmentBuilder.create(project, debug, configuration).build())
        val handler = NopProcessHandler()
        val result = state.createExecutionResult(handler)
        Disposer.register(testRootDisposable, result.executionConsole)
        assertSame(handler, result.processHandler)
        assertNotNull(result.executionConsole.component)
    }

    fun testDebugUsesTheDebugExecutor() {
        val (settings, executor) = debug("api:start")
        assertEquals(DefaultDebugExecutor.EXECUTOR_ID, executor.id)
        assertInstanceOf(settings.configuration, NodeDebugMoonRunConfiguration::class.java)
        assertEquals("api:start", (settings.configuration as MoonRunConfiguration).target)
    }

    fun testDebugCopiesAConfigurationThatCannotBeDebugged() {
        val plain = addPlainConfiguration()
        val (settings, _) = debug("api:start")
        val configuration = settings.configuration as MoonRunConfiguration
        assertInstanceOf(configuration, NodeDebugMoonRunConfiguration::class.java)
        assertEquals("api:start", configuration.target)
        assertTrue(configuration.force)
        assertEquals("--port 3000", configuration.arguments)
        // The run manager keeps the configuration of the user without a change.
        assertEquals(MoonRunConfiguration::class.java, plain.configuration.javaClass)
        assertTrue(RunManager.getInstance(project).allSettings.contains(plain))
    }

    fun testWithoutTheProviderAConfigurationThatCannotBeDebuggedHasNoCopy() {
        val plain = addPlainConfiguration().configuration as MoonRunConfiguration
        ExtensionTestUtil.maskExtensions(MoonRunConfigurationProvider.EP_NAME, emptyList(), testRootDisposable)
        assertNull(MoonTaskRunner.debugConfiguration(plain))
    }

    fun testWithoutTheJavaScriptDebuggerTheIdeCannotDebug() {
        maskDebugRunners()
        assertFalse(MoonTaskRunner.canDebug(project))
        assertNull(MoonTaskRunner.debugConfiguration(configuration()))
    }

    fun testWithoutTheJavaScriptModuleTheIdeCannotDebug() {
        // maskDebugRunners uses the provider. Thus mask the provider after the runners.
        maskDebugRunners()
        ExtensionTestUtil.maskExtensions(MoonRunConfigurationProvider.EP_NAME, emptyList(), testRootDisposable)
        assertFalse(MoonTaskRunner.canDebug(project))
    }

    fun testWithoutTheJavaScriptModuleTheFactoryMakesAConfigurationThatCannotBeDebugged() {
        ExtensionTestUtil.maskExtensions(MoonRunConfigurationProvider.EP_NAME, emptyList(), testRootDisposable)
        val configuration = configuration()
        assertEquals(MoonRunConfiguration::class.java, configuration.javaClass)
        assertNull(ProgramRunner.getRunner(DefaultDebugExecutor.EXECUTOR_ID, configuration))
        assertNotNull(ProgramRunner.getRunner(DefaultRunExecutor.EXECUTOR_ID, configuration))
    }
}

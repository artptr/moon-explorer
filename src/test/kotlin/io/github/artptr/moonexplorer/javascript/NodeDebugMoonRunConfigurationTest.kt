package io.github.artptr.moonexplorer.javascript

import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.runners.ExecutionEnvironmentBuilder
import com.intellij.execution.runners.ProgramRunner
import com.intellij.javascript.debugger.CommandLineDebugConfigurator
import com.intellij.javascript.nodejs.debug.NodeDebugRunConfiguration
import com.intellij.javascript.nodejs.execution.NodeBaseRunProfileState
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.artptr.moonexplorer.run.MoonRunConfiguration
import io.github.artptr.moonexplorer.run.MoonRunConfigurationProvider
import io.github.artptr.moonexplorer.run.MoonRunConfigurationType
import io.github.artptr.moonexplorer.run.MoonTaskRunner

/** The tests load the JavaScript plugin and the JavaScript debugger plugin. Refer to ADR 0009. */
class NodeDebugMoonRunConfigurationTest : BasePlatformTestCase() {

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

    fun testWithoutTheJavaScriptModuleTheFactoryMakesAConfigurationThatCannotBeDebugged() {
        ExtensionTestUtil.maskExtensions(MoonRunConfigurationProvider.EP_NAME, emptyList(), testRootDisposable)
        val configuration = configuration()
        assertEquals(MoonRunConfiguration::class.java, configuration.javaClass)
        assertNull(ProgramRunner.getRunner(DefaultDebugExecutor.EXECUTOR_ID, configuration))
        assertNotNull(ProgramRunner.getRunner(DefaultRunExecutor.EXECUTOR_ID, configuration))
    }
}

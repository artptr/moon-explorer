package io.github.artptr.moonexplorer.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.KillableColoredProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.cli.MoonCli
import io.github.artptr.moonexplorer.settings.MoonExecutableService

/**
 * Makes the command line `moon <args>` in the workspace root of [project]. The run configurations and [MoonCommandRunner] use it.
 * Thus all moon commands of the user use the same moon executable and the same workspace root.
 * The command uses the workspace root and the executable of the last successful load. Thus it uses the same workspace as the tree.
 * If no load is complete, or if the path in the settings changed after the load, the function finds the values again.
 * Throws [ExecutionException] with a message for the user if the plugin cannot find the workspace or moon.
 * The function reads the file system. Call this function on a background thread.
 */
internal fun moonCommandLine(project: Project, args: List<String>): GeneralCommandLine {
    val service = project.service<MoonExecutableService>()
    val last = service.lastSuccessfulLoad()
    val root = last?.workspaceRoot ?: service.workspaceRoot()
        ?: throw ExecutionException(MoonExplorerBundle.message("run.configuration.error.noWorkspace"))
    val executable = service.executableFor(root).executable
        ?: throw ExecutionException(MoonExplorerBundle.message("run.configuration.error.moonNotFound"))
    return MoonCli.consoleCommandLine(executable, root, args)
}

/** Starts [commandLine]. The user can stop the process. When the process stops, the console shows its exit code. */
internal fun startMoonProcess(commandLine: GeneralCommandLine): ProcessHandler =
    KillableColoredProcessHandler(commandLine).also(ProcessTerminatedListener::attach)

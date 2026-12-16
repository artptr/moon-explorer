# 0009. Use the JavaScript plugin as an optional dependency for the Debug action

- Status: Accepted
- Date: 2026-12-16

## Context

Issue [#136](https://github.com/artptr/moon-explorer/issues/136) adds the **Debug** action to the moon run configuration.
The usual case is a Node.js task that does not stop, for example `api:start` or `admin:dev`.
The IDE must attach the JavaScript debugger to each Node.js process that moon starts. The user must not attach the debugger manually.

In a manual test, `NODE_OPTIONS=--inspect=0 moon run api:start` gave 3 Node.js processes with a debugger port.
With `NODE_OPTIONS=--inspect`, all processes tried to use the port 9229, and the run failed.
The script `node_modules/.bin/moon` is also a Node.js process. Thus it uses the port before moon starts a task.

The JavaScript debugger is in two bundled plugins:

- The JavaScript plugin (`JavaScript`) contains the interfaces for Node.js run configurations.
- The JavaScript debugger plugin (`JavaScriptDebugger`) contains the program runner for the **Debug** executor.

WebStorm and IntelliJ IDEA contain these plugins. Other IDEs, for example RustRover, contain them only if the user installs them. The user can disable them.

The team examined these builds of IntelliJ IDEA on 2026-12-16:

- 2025.3.6.3, build 253.33813.120
- 2026.2.6, build 262.13037.15
- 2026.3.2, build 263.9005.22

The three builds have the same signatures for these classes:

- `com.intellij.javascript.nodejs.debug.NodeDebugRunConfiguration`: an interface for a run configuration.
  The method `getInterpreter()` gives the Node.js interpreter. By default, the interpreter is null. By default, the configuration has no debugger port.
- `com.intellij.javascript.nodejs.execution.NodeBaseRunProfileState`: an interface for the state of a run.
  The IDE calls `startProcess(CommandLineDebugConfigurator)` on a background thread. Then it calls `createExecutionResult(ProcessHandler)` on the EDT.
  The npm run configuration of WebStorm uses this interface.
- `com.intellij.javascript.debugger.CommandLineDebugConfigurator`: the object that adds the debugger settings to a command line.
  The method `afterBaseConfiguring(GeneralCommandLine)` changes a `GeneralCommandLine`.
- `com.intellij.javascript.nodejs.interpreter.NodeJsInterpreterManager`: gives the Node.js interpreter of the IDE project.

These classes do not have the annotations `@ApiStatus.Internal` or `@ApiStatus.Experimental`.
The JavaScript plugin is not open source. JetBrains does not say that this API will not change.

The class `com.jetbrains.nodeJs.NodeDebugProgramRunner` in the JavaScript debugger plugin is not public.
It runs each configuration that implements `NodeDebugRunConfiguration` with the **Debug** executor.
If the registry key `js.debugger.use.node.options` is true (the default) and the configuration has no debugger port, the runner does these steps:

1. It gives a configurator to the state. The configurator adds `--require <debugConnector.js>` to `NODE_OPTIONS`. It keeps the old value of `NODE_OPTIONS`.
2. Each Node.js process loads `debugConnector.js`. The script opens the debugger on a free port and tells the port to the IDE.
3. The IDE attaches the debugger to each process.

`debugConnector.js` does not attach the debugger to some helper processes of npm and Yarn. The list of these processes is in the script. It has no API.
Thus the debugger also attaches to `node_modules/.bin/moon` and to the Node.js processes of the task dependencies.

These conditions apply:

1. Principle 4 in [vision.md](../product/vision.md) says that the plugin uses only the IntelliJ Platform. The JavaScript plugin is not necessary. Thus the dependency must be optional.
2. Rule 9 in `AGENTS.md` says that each new dependency must have a record in an issue or an ADR.
3. The issue uses the environment variables of the run configuration from issue [#135](https://github.com/artptr/moon-explorer/issues/135).
4. Rule 5 in `AGENTS.md` says that the plugin must not block the EDT. The command line of moon reads the file system.

## Options

### Option A: Optional dependency and the program runner of the IDE

Add an optional dependency on `JavaScript`. When the JavaScript plugin is active, the run configuration implements `NodeDebugRunConfiguration`.
For the **Debug** executor, the state implements `NodeBaseRunProfileState`. The program runner of the IDE starts the debug session.

- Good: The method is the same as for npm scripts in WebStorm. Each Node.js process gets a free port.
- Good: The plugin uses only public interfaces. It does not use the program runner directly.
- Bad: A run configuration can implement the interface only if its class is a subclass. The class must not load the JavaScript classes when the plugin is disabled.
- Bad: A later JavaScript plugin can change the interfaces.

### Option B: A program runner of Moon Explorer

Write a program runner that does the steps of `NodeDebugProgramRunner`.

- Good: The run configuration class does not change.
- Bad: The plugin must copy the logic of the debug connector. This logic uses classes that are not public, for example `NodeOptionsVariableDebugConfigurator`.

### Option C: A fixed `NODE_OPTIONS` value, and the user attaches the debugger

The **Debug** action adds `NODE_OPTIONS=--inspect=0`. The user attaches the debugger with **Run | Attach to Process**.

- Good: The plugin has no new dependency.
- Bad: The user must find the correct process. The issue does not accept that the user attaches the debugger manually.

### Option D: Necessary dependency on the JavaScript plugin

- Good: All code can use the JavaScript classes.
- Bad: An IDE without the JavaScript plugin cannot load Moon Explorer. This does not agree with principle 4.

## Decision

Use option A. Moon Explorer has an optional dependency on `JavaScript`.
An extension point gives the class of the moon run configuration. The optional descriptor registers a subclass that implements `NodeDebugRunConfiguration`.

Obey these rules:

1. Register the extensions that use the JavaScript plugin in `src/main/resources/META-INF/moon-explorer-javascript.xml`. Do not register them in `plugin.xml`.
2. Put the classes that use the classes of the JavaScript plugin in the package `io.github.artptr.moonexplorer.javascript`. The test `JavaScriptImportBoundaryTest` does a check of this rule.
3. The factory of the moon run configuration type gets the configuration from the extension point `io.github.artptr.moonexplorer.runConfigurationProvider`.
   If the extension point has no extension, the factory makes a `MoonRunConfiguration`. All configurations come from the template of the factory. Thus all configurations get the same class.
   If no program runner can debug a configuration, the **Debug** item of the **Moon** tool window debugs a copy from the provider.
4. Add the JavaScript plugin to the build with `bundledPlugin("JavaScript")` in `build.gradle.kts`. Add the JavaScript debugger plugin to the tests only, with `testBundledPlugin("JavaScriptDebugger")`.
5. The subclass changes only the state of the **Debug** executor. The **Run** executor uses the state of `MoonRunConfiguration`.
6. The Node.js interpreter of the configuration is the Node.js interpreter of the IDE project.
7. The state calls only `afterBaseConfiguring` of the configurator. It does not call `configure(NodeTargetRun)`, because moon is not a Node.js script.
   It also does not call `beforeBaseConfiguring`. That function adds `--inspect` to the parameters of the command, and moon cannot use this parameter.
   If `afterBaseConfiguring` does not change `NODE_OPTIONS`, the state stops the debug session with an error message.
8. Before the configurator changes the command line, copy `NODE_OPTIONS` from the parent environment to the command line. Thus the debugger keeps the value of the user.
9. The **Debug** action adds the option `--force` to `moon run`. The setting **Debug always runs without the cache (--force)** on the settings page turns off this option. The default value is on.
10. The **Moon** tool window shows **Debug** for one selected task only if a program runner can debug a moon run configuration.

The answers to the questions in the issue are:

- **Cache**: If moon gets the task output from the cache, no process starts, and the debugger does not stop. Then the plugin can seem to have a defect.
  Thus the **Debug** action adds `--force` by default. moon then also runs the dependencies again. The user can turn off the setting.
- **Dependencies**: The debugger also attaches to `node_modules/.bin/moon` and to the Node.js processes of the dependencies. The plugin cannot remove these processes from the debug session. This is satisfactory.
- **Other languages**: The decision is for Node.js only. The plugin does not debug tasks in other languages, for example Rust or Go.

## Consequences

- When the JavaScript plugin and the JavaScript debugger plugin are active, the IDE shows **Debug** for moon tasks. The run toolbar, the gutter icons in `moon.yml`, and the **Moon** tool window show it. The gutter icons of global tasks in `.moon/tasks/` show only **Run** items.
- When the JavaScript plugin is disabled, the IDE does not load the subclass. **Debug** is not available. All other functions operate.
  When only the JavaScript debugger plugin is disabled, no program runner can debug the configuration. **Debug** is not available.
- The **Debug** tool window shows a process for `node_modules/.bin/moon` and for each Node.js process of the dependencies.
- With the default setting, each debug session runs all tasks again, also the dependencies. A dependency with a long build makes the start of the session slow.
- In some conditions, the runner does not use the debug connector. Then it gives a configurator that adds only `--inspect` with one port. Examples:
  - The user sets the registry key `js.debugger.use.node.options` to false.
  - The Node.js interpreter is older than version 12, and the path of the debug connector contains a space or a quotation mark.
  - The runner cannot extract the debug connector.

  The debugger then cannot attach. The plugin stops the debug session and shows an error message.
- If the JavaScript plugin unloads without a restart of the IDE, the configurations of the IDE project keep their class until the IDE restarts.
- If the JavaScript plugin loads without a restart of the IDE, the run manager keeps the template that it made before. It also keeps the configurations from that template.
  Until the IDE restarts, the run toolbar and the gutter icons do not show **Debug** for them. The **Debug** item of the **Moon** tool window operates, because it debugs a copy.
- A later JavaScript plugin can change the interfaces. The command `./gradlew verifyPlugin` finds a changed signature. The tests use only the IDE of the build.
- The tests always load the JavaScript plugin. Thus no test finds a `NoClassDefFoundError` at runtime. The import test from rule 2 finds the cause of this error before the merge.

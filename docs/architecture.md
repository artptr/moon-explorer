# Architecture

## 1. Platform

| Item | Value |
|------|-------|
| Plugin ID | `io.github.artptr.moonexplorer` |
| Language | Kotlin |
| Build tool | Gradle, with the IntelliJ Platform Gradle Plugin 2.x |
| Target platform | IntelliJ Platform 2025.3 and later |
| JDK | 21 |
| Platform dependencies | `com.intellij.modules.platform` and `com.intellij.modules.lang` (all IntelliJ-based IDEs). **Search Everywhere** and **Run Anything** are in the `lang` module. |
| Optional dependencies | `org.jetbrains.plugins.yaml` (the YAML plugin) for the run icons in the gutter and the file type of `moon.yml` and `moon.yaml`. Refer to [ADR 0004](adr/0004-yaml-plugin-optional-dependency.md) and [ADR 0005](adr/0005-yaml-file-type-and-task-hints.md). `com.intellij.modules.json` (the JSON plugin) for the JSON schemas of the moon configuration files. Refer to [ADR 0006](adr/0006-json-schema-provider.md). |

## 2. Current structure

The plugin has four layers. Each layer uses only the layers below it. The test `LayerBoundaryTest` has a table of the packages that each package can use. It finds a use of a package that is not in the table. It ignores comments.

1. **UI layer** (`ui`): tool windows and actions.
2. **Model layer** (`model`): data classes for the workspace, projects, and tasks. A service of the IDE project keeps the current model.
3. **Settings layer** (`settings`): the settings state, the state of the tree view, and the settings page. A service finds the `moon` executable with the settings. Refer to [ADR 0007](adr/0007-settings-package-position.md).
4. **CLI layer** (`cli`): finds the workspace root, starts the `moon` executable, and gives its output.

The model layer does not use Swing. The CLI layer does not use the IntelliJ PSI.
The parser of the moon JSON output is in the model layer. Thus the CLI layer does not use the model classes.

The `settings` package uses only the `cli` package and the root package of the plugin. Thus it does not use `model`, `run`, or `ui`.
After Apply, the settings page sends a message on the topic `settings.MoonSettingsListener`. `model.MoonSettingsChangeListener` gets the message and loads the tasks again.

The `yaml` package contains the classes that use the YAML plugin. Only this package can use the classes of `org.jetbrains.yaml`. The file `META-INF/moon-explorer-yaml.xml` registers the extensions that operate only when the YAML plugin is active. These extensions are in the packages `yaml`, `config`, and `ui`. The IDE loads this file only when the YAML plugin is active. The test `YamlImportBoundaryTest` finds a use of a YAML class in a different package.

The `config` package contains the hints, the inheritance icons, and the inspection of the moon configuration files. It reads the PSI of the files with the converters.

The function `config.openConfigFile` is the only function that opens a configuration file at a task key. **Jump to Source**, the hints, and the inheritance icons use it. The `ui` package uses the `config` package for this function. The `config` package does not use the `ui` package.

If a converter can read the file, only the converter finds the key. If no converter can read a YAML file, a text search in the document finds the key. For example, no converter reads YAML if the YAML plugin is not active.

The run icons, the hints, the inheritance icons, and **Go to Declaration** find the task keys with `config.configSyntax`. Thus they find the same keys. For example, a key in the second YAML document of a file has no run icon and no hint.

The `schema` package contains the mapping of the moon configuration files to the JSON schemas, and the service that keeps this mapping. It does not use the JSON plugin.

The `json` package contains the classes that use the JSON plugin. Only this package can use the classes of `com.jetbrains.jsonSchema`. The file `META-INF/moon-explorer-json.xml` registers the extensions of this package and the startup activity of the `schema` package. The IDE loads this file only when the JSON plugin is active. The test `JsonImportBoundaryTest` finds a use of a JSON class in a different package.

The `run` package contains the run configuration for moon tasks. The configuration runs this command in the workspace root: `moon run <targets> [--affected] [--force] [-- <arguments>]`. moon gives the arguments after `--` to the task command. Thus the options of moon are before `--`. The configuration also sets the environment variables of the moon process.

The **Debug** command line is the same command line with two changes. If the setting `settings.MoonSettings.debugWithoutCache` is on, the command has `--force`. The environment also contains `NODE_OPTIONS` of the parent environment, because the debugger adds its options to this variable.

The factory of the run configuration type gets the class of the configurations from the extension point `runConfigurationProvider`. If the extension point has no extension, the factory makes a `run.MoonRunConfiguration`. Refer to [ADR 0009](adr/0009-javascript-plugin-optional-dependency.md).

The `javascript` package contains the classes that use the JavaScript plugin. Only this package can use the classes of `com.intellij.javascript`, `com.intellij.lang.javascript`, and `com.jetbrains.nodejs`. The file `META-INF/moon-explorer-javascript.xml` registers the provider of this package. The IDE loads this file only when the JavaScript plugin is active. The test `JavaScriptImportBoundaryTest` finds a use of a JavaScript class in a different package.

The provider makes `javascript.NodeDebugMoonRunConfiguration`, a subclass of `run.MoonRunConfiguration`. The program runner of the JavaScript debugger runs this subclass with the **Debug** executor. It attaches the debugger to each Node.js process that moon starts. The **Run** executor uses the state of `run.MoonRunConfiguration`.

The `run` package is not in the list of layers. It uses `model`, `settings`, and `cli`. Only `ui` and `javascript` use `run`.

| Component | Class | Registration |
|-----------|-------|--------------|
| Tool window **Moon** | `ui.MoonToolWindowFactory`, `ui.MoonTasksPanel` | `plugin.xml` |
| Tree nodes, renderer, and the text for the speed search and **Search Everywhere** | `ui.TaskTreeModel.kt` | None |
| Action **Refresh** in the group `MoonExplorer.TasksToolbar` | `ui.RefreshTasksAction` | `plugin.xml` |
| Action **Select Opened File** in the group `MoonExplorer.TasksToolbar`, and the search for the project of a file | `ui.SelectOpenedFileAction`, `model.findProjectForFile` | `plugin.xml` |
| State of the tasks for the IDE project | `model.MoonTasksService` | None (light service) |
| Load of the tasks when the IDE project opens | `model.MoonTasksStartupActivity` | `plugin.xml` |
| Automatic refresh after a change of a moon configuration file | `model.MoonConfigFileListener`, `model.MoonConfigFiles` | `plugin.xml` (`projectListeners`) |
| Notification when a refresh fails after a successful load | `ui.RefreshFailureNotifier`, `ui.UiServicesStartupActivity`, notification group `Moon Explorer` | `plugin.xml` for the startup activity and the notification group. `RefreshFailureNotifier` is a light service. |
| Action **Show Refresh Error** in the group `MoonExplorer.TasksToolbar` | `ui.ShowRefreshFailureAction` | `plugin.xml` |
| Load of the tasks and the result state. After a successful load, the loader finds the configuration files of the projects and the tasks on the disk (`model.findExistingConfigFiles`). The state keeps these files until the next successful load. After a failed load, `TasksState.Stale` keeps the files of the last successful load. If the tasks and the files did not change, the loader keeps the last state. Thus the plugin does not make the inheritance index (`model.InheritanceIndex`) again | `model.TasksLoader`, `model.TasksState` | None |
| Parser of `moon query projects`. The parser also reads the configuration files of the tasks from `config.tasks` and `inherited.layers`. It reads the filter of the inherited tasks from `config.workspace.inheritedTasks` and all task IDs from `taskTargets` | `model.QueryProjectsParser` | None |
| Parser of `moon task-graph --json`. The parser reads the dependencies and the merge strategies from the key `data` | `model.TaskGraphParser` | None |
| Index of the task inheritance and of the targets of the task keys, one index for each load. The run icons and the hints use the same index. The index does not use the task graph. When the hints show the merge strategies or the dependents, the plugin reads them from the task graph. If the task graph is not available, the merge strategies come from `moon query projects` | `model.InheritanceIndex` | None |
| Structure of a configuration file, without the format of the file. A converter for each format makes it. Refer to ADR 0005 | `config.ConfigSyntax`, `config.ConfigConverter`, `yaml.YamlConfigConverter` | `plugin.xml` (extension point `configConverter`), `moon-explorer-yaml.xml` |
| Category (`settings.TaskCategory`) and main group (`settings.TaskGrouping`) of the tree, and the action group `MoonExplorer.GroupBy`. `settings.MoonSettings` keeps them in the workspace file. `ui.valuesFor` gives the category values of a project | `ui.CategoryNoneAction`, `ui.CategoryStackAction`, `ui.CategoryLayerAction`, `ui.CategoryTagAction`, `ui.GroupByProjectAction`, `ui.GroupByTaskNameAction` | `plugin.xml` |
| Pinned tasks: the node **Pinned** at the top of the tree, and the actions **Pin Task** and **Unpin Task** in the group `MoonExplorer.TaskPopup`. `settings.MoonSettings` keeps the targets in the workspace file | `ui.PinnedNode`, `ui.UnavailableTaskNode`, `ui.PinTaskAction`, `ui.UnpinTaskAction` | `plugin.xml` |
| Find the workspace root | `cli.MoonWorkspaceLocator` | None |
| Find the `moon` executable | `cli.MoonExecutableLocator`, `settings.MoonExecutableService` | None (light service) |
| Settings of the IDE project | `settings.MoonSettings` | None (light service) |
| Settings page **Settings \| Tools \| Moon Explorer** | `settings.MoonSettingsConfigurable` | `plugin.xml` |
| Load of the tasks after Apply on the settings page | `settings.MoonSettingsListener`, `model.MoonSettingsChangeListener` | `plugin.xml` (`projectListeners`) |
| Run configuration type **moon** | `run.MoonRunConfigurationType`, `run.MoonRunConfiguration` | `plugin.xml` |
| **Debug** action for moon run configurations. The run toolbar, the gutter icons in `moon.yml`, and the **Debug** item of a task in the **Moon** tool window use it. The item is visible only if a program runner can debug a moon run configuration | `run.MoonRunConfigurationProvider`, `javascript.NodeDebugMoonRunConfiguration`, `javascript.MoonNodeDebugState`, `ui.DebugTaskAction`, `run.MoonTaskRunner` (`debug`, `canDebug`) | `plugin.xml` (extension point, action), `moon-explorer-javascript.xml` (provider) |
| Find, make, and run a configuration for one task or for a list of targets. A saved configuration has priority over a temporary configuration. The function `editConfiguration` opens the configuration of a task in the platform dialog `RunDialog` | `run.MoonTaskRunner` | None |
| Make the command line `moon <args>` in the workspace root, and start the moon process. The run configurations and `run.MoonCommandRunner` use it. Thus all moon commands use the same moon executable and give the same errors. A run uses the workspace root and the executable of the last successful load | `run.MoonCommandLine.kt` (`moonCommandLine`, `startMoonProcess`) | None |
| Actions **Run** and **Edit '\<target\>' Settings...** in the group `MoonExplorer.TaskPopup` | `ui.RunTaskAction`, `ui.EditTaskSettingsAction` | `plugin.xml` |
| Actions **Run in N Projects** and **Run Affected in N Projects** for a task name node in the group `MoonExplorer.TaskPopup`. The same group has **Run N Tasks** for two or more task nodes. The panel gives the tasks with the data keys `SELECTED_TASK_NAME_TASKS` and `SELECTED_TASKS` | `ui.RunInProjectsAction`, `ui.RunAffectedInProjectsAction`, `ui.RunSelectedTasksAction` | `plugin.xml` |
| Action **Jump to Source** in the group `MoonExplorer.TaskPopup`, with the shortcuts of the IDE action **Jump to Source**. The action opens the configuration file of a task or a project. The panel gives the selection and the tasks with the data keys `SELECTED_TASK`, `SELECTED_PROJECT`, and `SHOWN_TASKS`. The action uses the configuration files of the last successful load. Thus the action does not read the disk to find the files. **Jump to Source**, the hints, and the inheritance icons use the same function `openConfigFile`. The function finds the line of the task key with the converter of the file. If no converter can read a YAML file, a text search finds the key (`config.TaskKeyTextSearch.kt`). If the function does not find the key, the IDE opens the first line | `ui.JumpToSourceAction`, `config.ConfigNavigation.kt`, `config.TaskKeyTextSearch.kt`, `model.TaskSources.kt` | `plugin.xml` |
| File type **Moon** for `moon.yml` and `moon.yaml`. It uses the YAML language. For the limits of the file type, refer to [ADR 0005](adr/0005-yaml-file-type-and-task-hints.md). | `yaml.MoonFileType` | `moon-explorer-yaml.xml` |
| Run icons in the gutter of the YAML configuration files: `moon.yml`, `moon.yaml`, and the files in `.moon/tasks/`. In the file of a project, the icon runs `<project>:<task>` with a run configuration. In a file in `.moon/tasks/`, the icon is different. Its tooltip shows the number of projects. Its popup has **Run in N Projects**, **Run Affected in N Projects**, and one item for each project. The projects come from `inherited.layers` of `moon query projects` and from the `workspace.inheritedTasks` settings of each project. The icons use only the data of the last successful load. Thus they do not start moon. The icons use the task keys of `config.configSyntax`, the same as the hints. | `ui.MoonTaskRunLineMarkerContributor`, `ui.MoonTaskRunConfigurationProducer`, `model.InheritanceIndex`, `ui.taskGutterInfo`, `ui.RunTargetsAction` | `moon-explorer-yaml.xml` |
| Update of the run icons, the inheritance icons, and the Code Vision hints in the open configuration files after a load | `ui.RunMarkersRefresher`, `ui.UiServicesStartupActivity` | `plugin.xml` for the startup activity. `RunMarkersRefresher` is a light service. |
| Code Vision hints and inheritance icons of the task inheritance. A file in `.moon/tasks/` has a hint at the top with the number of projects. A global task that merges has a hint and a gutter icon. A global task with direct dependents has a hint with their number. The file of a project has a hint above the key `tasks`. A local task that merges has a hint and a gutter icon. The hints and the icons use only the data of the last successful load | `config.ConfigInsights`, `config.MoonCodeVisionProvider`, `config.MoonInheritanceLineMarkerProvider`, `config.HintListStep` | `plugin.xml`, `moon-explorer-yaml.xml` |
| Inspection of the entries of `workspace.inheritedTasks` in the file of a project. An entry with a global task ID that no file in `inherited.layers` of the project contains has a warning. The quick fix removes the entry. The converter gives the change of the text. **Go to Declaration** opens the global task in each inherited file, and the completion gives the global task IDs. These functions use only the data of the last successful load | `config.MoonInheritedTasksInspection`, `config.RemoveInheritedTasksEntryFix`, `config.MoonInheritedTasksGotoDeclarationHandler`, `config.MoonInheritedTasksCompletionContributor`, `config.ConfigInsights` | `plugin.xml` for the handler, `moon-explorer-yaml.xml` for the inspection and the completion |
| Find and run a task in the **All** tab of **Search Everywhere** | `ui.MoonTaskSearchContributor` | `plugin.xml` (`searchEverywhereContributor`) |
| Complete and run moon commands in **Run Anything**. `moon run <target>` uses a run configuration. Other moon commands use `run.MoonCommandRunner`. If the IDE project has no moon workspace, the provider does not complete or run moon commands | `ui.MoonRunAnythingProvider`, `run.MoonCommandRunner`, notification group `Moon Explorer commands` | `plugin.xml` (`runAnything.executionProvider`, `notificationGroup`) |
| Action **Execute Moon Task** in the group `MoonExplorer.TasksToolbar`. The action opens **Run Anything** with the text `moon ` through `RunAnythingManager.show`, the same as the Gradle action **Execute Gradle Task**. The action is available in all states except one: the plugin found that the IDE project has no moon workspace (`TasksState.hasWorkspace`). The moon commands in **Run Anything** use the same rule. Thus the action is also available during the first load and after a failure | `ui.ExecuteMoonTaskAction` | `plugin.xml` |
| JSON schemas of the moon configuration files. The provider gives the local schemas in `.moon/cache/schemas/` to `moon.yml`, to the files in `.moon/`, and to `template.yml` in the template directories. If a schema file does not exist for a new root or after a load, the service runs `moon sync config-schemas --force`. If moon fails, the provider uses the schemas on the moon website until the local files exist. After each load, the service runs `moon templates --json` to find the template directories. Refer to [ADR 0006](adr/0006-json-schema-provider.md) | `schema.MoonSchemaService`, `schema.SchemaMapping`, `schema.TemplatesParser`, `schema.MoonSchemaStartupActivity`, `json.MoonJsonSchemaProviderFactory`, `json.MoonSchemaResetter` | `moon-explorer-json.xml` (`JavaScript.JsonSchema.ProviderFactory`, `postStartupActivity`, `projectListeners`). `MoonSchemaService` is a light service. |
| Start of the `moon` executable | `cli.MoonCli` | None |
| Resource bundle | `MoonExplorerBundle` | `plugin.xml` |
| Moon icon for the classic UI (`icons/`), for the new UI (`icons/expui/`), and the outline for the tool window. The icons come from the moon repository (MIT License) | `MoonIcons` | None. The tool window in `plugin.xml` refers to `MoonIcons.ToolWindow`. |
| Plugin suggestion for an IDE project that has `@moonrepo/cli` in `package.json` | None | `plugin.xml` (`dependencySupport`) |

**NOTE:** The layers come from the proposal in the first version of this file. Record each later change to the layers in an ADR in [adr/](adr/).

## 3. Data flow

1. The plugin finds the workspace root. It starts at the IDE project directory and goes up through the parent directories. The workspace root has a `.moon/` directory with a `workspace.*` file.
2. The plugin finds the `moon` executable one time. Then it runs `moon query projects` and `moon task-graph --json` in the workspace root at the same time. In moon v2, the output of `moon query projects` is always JSON.
3. The plugin reads the output of the two commands with Gson. The IntelliJ Platform contains Gson. Thus the plugin has no new dependency.
4. The service sets the new state. The tool window shows the tree or a message. If the load fails after a successful load, the tree keeps the last tasks. Refer to section 6.
5. The tree and the run icons do not use the output of `moon task-graph --json`. Thus they do not wait for this command.
6. The service adds the task graph to the state. Until the command completes, the state keeps the task graph of the last load. If the command fails, the state has no task graph. The load does not fail.
   If the task graph is available before the tasks, the service sets one state with the tasks and the task graph. If `moon query projects` fails, the plugin stops `moon task-graph`.
7. When a moon configuration file changes, the plugin starts a new load. Refer to section 6.
8. When the JSON plugin is active, `schema.MoonSchemaService` monitors the state. After a load completes, it runs `moon templates --json`. Then the JSON schema service of the IDE finds the schemas again. Refer to [ADR 0006](adr/0006-json-schema-provider.md).

**NOTE:** The `cli` and `model` packages give the cause of a failure as a type, for example `MoonFailure.ExitCode` or `OutputProblem.NoProjects`. `TasksLoader` changes each `CliFailure` into a `MoonFailure` of the model layer. Thus the `ui` package does not use the `cli` package. The `ui` package gets the text for each cause from `MoonExplorerBundle`. Some messages also contain an error text from moon, from the IntelliJ Platform, or from the JSON parser. The bundle message contains this text without change.

The output of `moon query projects` contains the `stack` value, the `layer` value, the tags (`config.tags`), and the tasks of each project. Thus the plugin does not start a moon process for each project.
The key `tasks` in the output does not contain internal tasks. moon writes internal tasks only in `taskTargets` and in the configuration of the project. The output of `moon query tasks` also does not contain internal tasks.
moon does not write the key `tasks` for a project without tasks. The tree does not show these projects.

The tree has two selections in the **Group By** menu. A separator divides them. Each selection does not change the other selection:

- **Main group**: **Project** or **Task Name**. This selection sets the structure in each category node.
- **Category**: **None**, **Stack**, **Layer**, or **Tag**. If the category is not **None**, the tree has a node for each value at the top. The projects without a value are in the last node, "(none)".

A project can have more than one tag. With the category **Tag**, the project is in the node of each tag. Thus the tree can show a task in more than one node. The actions on the selected tasks, projects, and task name nodes use each task and each project one time.

After a change of the category, the main group, or the tags of a project, the tree selects the selected tasks and projects again. If an item is in more than one node, the tree uses the first node that agrees with the first applicable rule in this list:

1. The node is in the old category node of the item. For example, after a change of the main group, the task stays in its tag node.
2. The node is in a category node that contains a different selected item. For example, a task goes to the tag node of its selected project.
3. The node is in the visible area of the tree.
4. The tree shows the node when you scroll. All parent nodes of the node are open.
5. The node is the first node of the item.

The user can pin tasks. If the user has pinned tasks, the tree shows the node **Pinned** at the top, above the category nodes. The node is the same in all group modes:

- The node shows the pinned tasks in the alphabetical sequence of their targets. Each task node shows the target and the description.
- A pinned task also stays at its usual location in the tree.
- The settings keep the targets in the sequence in which the user pinned them. Thus a later version can let the user set the sequence.
- If the last loaded tasks do not contain a pinned target, the node of the target shows the target in gray text. The user cannot run the task, but the user can unpin it. The plugin does not remove the target. If a refresh fails, the tree keeps the last tasks. Thus the target stays available.
- The tree opens the node **Pinned** when the tree shows it for the first time. After that, the tree keeps the node open or closed.
- A change of the group mode does not move a selected task into the node **Pinned**. A selected node in the node **Pinned** stays selected.
- If the workspace has no tasks, the tree shows only the node **Pinned**. Thus the user can unpin the tasks. If the user has no pinned tasks, the tool window shows the message for a workspace without tasks.
- The speed search of the tree finds a pinned task two times: in the node **Pinned** and at the usual location.

**Select Opened File** uses these rules for the project node:

1. The project node contains the selection.
2. The category node of the project node contains the selection.
3. The rules 3 to 5 of the list above.

The plugin keeps the two selections in the workspace file of the IDE project. The plugin changes the setting of version 0.1.0 to the two selections. The plugin changes the old value **Stack** to the category **Stack** and the main group **Project**.

## 4. Find the `moon` executable

All moon commands of the plugin use the same executable.
The plugin finds the `moon` executable one time for each load. `settings.MoonExecutableService` keeps the workspace root and the executable of the last successful load.
A run and the schema commands use these values. Thus a run uses the same workspace as the tool window.

A failed load keeps the values, the same as the tree keeps the tasks. A load that finds no workspace removes them.
If no load is complete, a run finds the values again.
If the path in the settings changes, the service does not give the kept values. Then the next load and the next run find the executable again.

The plugin examines these locations in this sequence. It uses the first executable that it finds.

1. The path in **Settings | Tools | Moon Explorer**, if the user set a path.
2. `node_modules/.bin/moon` in the workspace root. On Windows, the plugin examines `moon.exe`, `moon.cmd`, `moon.bat`, and `moon.com`.
3. The `shims` and `bin` directories of proto: `$PROTO_HOME`, or `~/.proto` if `PROTO_HOME` is not set.
4. The directories in `PATH`.

A `~` at the start of the path in the settings or of `PROTO_HOME` is the home directory of the user.
A relative path in the settings starts at the workspace root.
On Windows, the plugin uses only files with the extension `exe`, `cmd`, `bat`, or `com`. Windows cannot start a file without an extension.
If the path in the settings is not valid or is not an executable file, the plugin examines the next locations. The settings page shows the executable that the plugin uses.

The plugin keeps the path setting in the workspace file of the IDE project. Thus the setting is not in version control.
If the plugin cannot find `moon`, the tool window shows the examined locations and a link to the settings page.

## 5. Time limit to load the tasks

The plugin stops `moon query projects` if it does not complete in the time limit. The tool window then shows a message and a link to the settings page.
The time limit also applies to `moon task-graph --json`. If the plugin stops this command, it only writes a warning in the IDE log.
`moon run` has no time limit. The task runs in the Run tool window until it stops or the user stops it.

The user sets the time limit in seconds in **Settings | Tools | Moon Explorer**. The default value is 60 seconds.
The settings page accepts only a whole number from 1 to 86400. In milliseconds, the maximum value is less than the maximum value of a Kotlin `Int`.
The plugin keeps the time limit in the workspace file of the IDE project.

`cli.MoonCli` does not read the settings, because the CLI layer does not use the `settings` package. `model.MoonTasksService` reads the time limit from `settings.MoonSettings` and gives it to `MoonCli`.

## 6. Automatic refresh

The plugin refreshes the tree when a moon configuration file changes. These files apply:

- The `moon.*` file of each project, for example `apps/web/moon.yml`.
- All files in `.moon/` in the workspace root, for example `.moon/workspace.yml` and `.moon/tasks/all.yml`.
- A directory that contains a project, if you delete, move, or rename it.

Files in `.moon/cache/` do not apply. moon writes these files when it runs a task.
A `.moon/workspace.*` file in the IDE project directory or in one of its parent directories also applies. A new file of this type can make a workspace or a nearer workspace root. If a load finds no workspace, only this file applies.

`model.MoonConfigFileListener` gets the changes from the VFS. The VFS also sends the changes from outside the IDE, for example from `git checkout`.

The listener does not read files and does not start moon. It calls `MoonTasksService.scheduleRefresh`. The service gives the root to the listener before moon starts. Thus a change during a load also causes a refresh.

The service waits 1 second. If more changes occur in this time, the service starts to wait again. Then it runs `moon query projects` one time.
A change in an IDE editor applies when the IDE saves the document. moon reads only the files on the disk.

**NOTE:** If `git checkout` makes a new project directory, the VFS can send an event only for the directory. Then the plugin does not see the new `moon.yml` file. A later change or a manual refresh corrects the tree.

During a load, the service gives the state `TasksState.Loading`. This state contains the last successful load, or null if no load was successful. Thus the tree, **Search Everywhere**, and **Run Anything** use the old tasks until the load completes.

If a load fails after a successful load, the service gives the state `TasksState.Stale`. This state contains the last successful load and the error. This rule applies to all loads: at startup, after **Refresh**, and after a change.

- The tree shows the tasks of the last successful load. The expanded nodes and the selected nodes do not change.
- `ui.RefreshFailureNotifier` shows a notification with the message for the failure. The notification has the action **Refresh**. The notification also has **Open Settings** if the plugin cannot find or start moon, or if moon did not complete in the time limit.
- The plugin shows a maximum of one notification. A new failure replaces it. A successful load closes it.
- While the state is `Stale`, the toolbar shows the action **Show Refresh Error** with a warning icon. The action shows the notification again. During the next load, `TasksState.Loading` keeps the failure. Thus the action stays available until the load completes.

If a load finds no workspace, the old tasks are not correct. The tool window then shows a message and the plugin closes the notification.
If a load fails and there was no successful load before it, the tool window shows the message for the failure instead of the tree.

## 7. Threading

All calls to the moon CLI run on a background thread in a coroutine.
The UI layer updates Swing components on the EDT only.
Refer to the skill `intellij-plugin-dev` for the full rules.

<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# Moon Explorer Changelog

## [Unreleased]

## [0.8.0] - 2026-12-17

### Added

- You can debug a moon task that runs Node.js, for example a development server. Select **Debug** for a moon run configuration in the run toolbar or in the gutter of `moon.yml`. You can also right-click a task in the **Moon** tool window. Then click **Debug**, for example **Debug 'api:start'**. The IDE attaches the JavaScript debugger to each Node.js process that moon starts. Each process gets a free debugger port. You do not attach the debugger manually.
- The **Debug** action adds `--force` to `moon run`. If moon gets a task from the cache, no process starts, and the debugger does not stop. With `--force`, moon also runs the dependencies again. To turn off this option, clear **Debug always runs without the cache (--force)** in **Settings | Tools | Moon Explorer**.
- The **Debug** action needs the JavaScript plugin and the JavaScript debugger plugin. WebStorm and IntelliJ IDEA contain them. Without the JavaScript plugin, the IDE does not show **Debug** for moon tasks, and all other functions operate.
- The debugger also attaches to `node_modules/.bin/moon` and to the Node.js processes of the task dependencies. Thus the **Debug** tool window can show more than one process.
- The field **Targets** of a moon run configuration completes the targets of the loaded tasks. The completion replaces only the target at the cursor.
- A moon run configuration shows a warning if the loaded tasks do not contain a target. The warning does not stop the run. The check ignores the target scopes of moon, for example `:build`, `^:build`, `~:build`, and `#tag:build`. It also ignores a target with a scoped project alias, for example `@scope/web:build`. The check cannot find other project aliases. If a target uses such an alias, ignore the warning.
- The settings page shows a warning if the path to moon is not an executable file. The warning shows the executable that the plugin uses. If the plugin cannot find moon, the page shows an error.

### Changed

- The settings page and the moon run configuration editor have shorter descriptions. The settings page has the groups **moon executable**, **Task loading**, and **Debugging**. The run configuration editor shows **Run only affected tasks (--affected)** and **Run again without the cache (--force)** below **Targets**.

## [0.7.0] - 2026-12-05

### Added

- You can pin tasks. To pin tasks, right-click one or more tasks in the **Moon** tool window. Then click **Pin Task**. The tree shows the pinned tasks in the node **Pinned** at the top, above the category nodes, in all group modes. The node shows the target and the description of each task, in alphabetical sequence. A pinned task also stays at its usual location. To remove a task from the node, click **Unpin Task**.
- The plugin keeps the pinned tasks in the workspace file of the IDE project. Thus other users do not see them. If moon does not report a pinned task, the plugin does not remove it. The node shows the target in gray text, and you cannot run the task. When moon reports the task again, you can run it again.

### Changed

- A run of a moon task uses the workspace root and the moon executable of the last successful load. Thus the run uses the same workspace as the tool window, and the plugin does not find moon again for each run. If you change the path to moon in the settings, the next run finds moon again. Before this change, a run sometimes used a different workspace root than the tool window, for example after `moon init` in a subdirectory.
- A load of the tasks finds the moon executable one time, not one time for each moon command.
- The action **Execute Moon Task** is available in all states except one: the plugin found that the IDE project has no moon workspace. The moon commands in **Run Anything** use the same rule. Thus you can use the action during the first load and after a failed load. For example, you can run a moon command that repairs the workspace. Before this change, the action was available only after a successful load.

### Fixed

- **Jump to Source** in the **Moon** tool window opens the line of a task key in a flow mapping, for example `tasks: {build: {command: 'x'}}`. It finds the task key with the same method as the hints and the gutter icons. Before this change, **Jump to Source** opened this file at the first line.
- The plugin operates with moon 2.0.0 and later versions. Before this change, the hints in the moon configuration files did not show the task dependents with moon 2.0 and 2.1.
- On macOS and Windows, the tool window shows the new tasks after a change of `Moon.yml` or of `.moon/Workspace.yml`. These file systems ignore the case of names, and moon reads these files. Before this change, the plugin did not refresh the tasks after a change of a configuration file with a name in a different case.
- On macOS and Windows, the moon configuration files get their JSON schemas even if the names have a different case, for example `Moon.yml` or `.moon/Workspace.yml`. These file systems ignore the case of names, and moon reads these files. Before this change, these files got no schema.
- On macOS and Windows, the editor shows the run icons and the hints of the tasks in `Moon.yml`. These file systems ignore the case of names, and moon reads this file. Before this change, a project file with a name in a different case had no run icons, no Code Vision hints, and no inheritance icons.

## [0.6.0] - 2026-11-27

### Added

- The moon configuration files get JSON schemas without a manual step. These files are `moon.yml`, `.moon/workspace.yml`, `.moon/toolchains.yml`, `.moon/extensions.yml`, all YAML and JSON files in `.moon/tasks/`, and `template.yml` in the template directories, also outside the workspace root. An incorrect key gives a warning, and code completion shows the keys. The same applies to the JSON forms of these files.
- The schemas come from `.moon/cache/schemas/`. Thus they agree with the moon version of the workspace and operate without a network connection. If the files do not exist, the plugin runs `moon sync config-schemas --force`. If moon fails, the IDE uses the schemas on the moon website until the files exist. The IDE downloads these schemas only if it can download remote schemas. The schemas operate only when the JSON plugin is active. The YAML plugin needs the JSON plugin. Thus if you disable the JSON plugin, the functions for YAML files also stop.
- After each load of the tasks, the plugin runs `moon templates --json` to find the template directories. If the workspace configuration has a template location in a Git repository or in npm, moon can use the network for this command.

### Changed

- The plugin runs `moon query projects` and `moon task-graph --json` at the same time. Thus the tasks load faster.
- The Code Vision hints and the gutter icons in the moon configuration files make their lists only when you click them. The IDE also keeps the data of the hints of each file until the file or the loaded tasks change. Thus the editor does less work while you type, also in a file in `.moon/tasks/` that many projects inherit.

### Fixed

- The run icons, the inheritance icons, and the Code Vision hints in the open moon configuration files change after each load of the tasks. Before this change, after one error, the plugin did not update these items until you opened the project again. Now the plugin writes a warning to the log and continues.

## [0.5.0] - 2026-11-11

### Added

- The IDE opens `moon.yml` and `moon.yaml` with the file type **Moon**. These files show the moon icon. The JSON schemas continue to operate. The file type operates only when the YAML plugin is active. The usual files in `.moon/` keep the YAML file type. The YAML keys contributor of **Search Everywhere** does not find the keys in `moon.yml` and `moon.yaml`.
- A file in `.moon/tasks/` shows Code Vision hints. The hint **Inherited by N projects** is at the top of the file. A global task that merges with a local task has the hint **Merged in N projects**. Click a hint to open a list of the projects. Then click a project to open its `moon.yml` file. In the list of a merged task, the file opens at the task key.
- To disable the Code Vision hints of the plugin, use **Settings | Editor | Inlay Hints**. The numbers in the hints change after the plugin loads the tasks again. If two or more tasks on one line have the same kind of hint, the line has one hint for these tasks. Example: `lint: 2 dependents; format: 1 dependent`.
- A global task that merges with a local task has an icon in the gutter. The list of the icon shows each project. It also shows the merge strategies that are not `append`, for example `web (args: prepend, deps: replace)`. The hints and the icon operate only in YAML files.
- The `moon.yml` file of a project shows Code Vision hints. The hint **N inherited tasks** is above the key `tasks`, or at the top of the file if the file has no key `tasks`. A local task that merges with a global task has a hint with the name of the global file. Example: **Merged with all.yml**. Click a hint to open a list. Then click an item to open the global task.
- A local task that merges with a global task has an icon in the gutter. The icon opens the global task. If the task merges with more than one global task or file, the icon opens a list. The tooltip shows the merge strategies that are not `append`.
- A global task with direct dependents has the hint **N dependents** in its file in `.moon/tasks/`. The list puts the dependents into groups by the target of the inherited task, for example `ui:lint`. The list also shows the internal tasks. Click an item to open the task key of the dependent. If the command `moon task-graph` fails, the IDE does not show this hint. The IDE shows the other hints.
- The `moon.yml` file of a project shows a warning on an entry of `workspace.inheritedTasks` if no inherited file of the project contains the global task. Example: `exclude: ['lnt']`. The quick fix **Remove entry** removes the entry. If the entry is the last item of `include`, the list becomes `[]`. Thus the project continues to inherit no tasks. To disable the inspection, use **Settings | Editor | Inspections | Moon**.
- In the entries of `workspace.inheritedTasks`, **Go to Declaration** opens the global task in the file in `.moon/tasks/`. If more than one file has the global task, the IDE shows a list of the files. The completion gives the global task IDs that the project can inherit.
- The plugin gives the file names `moon.yml` and `moon.yaml` to JetBrains Marketplace. After the release, JetBrains Marketplace can use these names. Then an IDE without the plugin can suggest Moon Explorer when you open one of these files.

### Changed

- The plugin also runs `moon task-graph --json` when it loads the tasks. The tree does not wait for this command. The time limit in **Settings | Tools | Moon Explorer** applies to each command.

## [0.4.0] - 2026-11-02

### Added

- The toolbar of the **Moon** tool window has the action **Execute Moon Task**. The action opens **Run Anything** with the text `moon `. Then select a target from the list, or type a moon command. The action is available after the plugin loads the tasks.
- The toolbar of the **Moon** tool window has the action **Moon Explorer Settings**. The action opens the **Settings** dialog on the page **Tools | Moon Explorer**. The action is always available. It is also available when the tool window shows an error.
- The task keys in moon configuration files have run icons in the gutter. In the `moon.yml` file of a project, the icon runs `<project>:<task>`. The context menu of the task key also has the item **Run**. In a file in `.moon/tasks/`, the icon is different, and the tooltip shows the number of projects that inherit the task. Click the icon. In the popup, select **Run in N Projects**, **Run Affected in N Projects**, or one project.
- The run icons use the tasks that the plugin loaded. A new task gets an icon after the plugin loads the tasks again. The run icons are only in YAML files. The YAML plugin is necessary for the run icons. If you disable the YAML plugin, all other functions operate.
- You can send a report of a plugin error to the maintainer. In the **IDE Internal Errors** dialog, click **Report to the Third-Party Plugin**. The IDE can also send reports of UI freezes that the plugin causes. The IDE sends the reports to JetBrains Marketplace only if you agree.
- A moon run configuration has the field **Arguments**. The configuration adds the arguments after `--`. moon gives these arguments to the task command, for example `moon run web:test -- src/app.test.ts`.
- A moon run configuration has the option **Run again without the cache**. This option adds `--force`. The configuration puts `--affected` and `--force` before `--`.
- A moon run configuration has the field **Environment variables**. The environment variables dialog has an option that adds the system environment variables. If you clear this option, the moon process gets only the variables of the configuration. Then add `PATH`. The npm package of moon uses `PATH` to find Node.js.

### Changed

- The context menu of a task in the **Moon** tool window has **Edit '\<target\>' Settings...** in place of **Create Run Configuration**. The action opens the run configuration of the task in the configuration dialog. The action does not open a configuration with the option **Run only the affected tasks**. If the task has no applicable run configuration, the dialog shows a new configuration. Click **OK** to save the configuration. If you click **Cancel**, the IDE does not save a new configuration.
- A saved run configuration and a temporary run configuration can have the same targets and the same option **Run only the affected tasks**. Then a run uses the saved configuration. This rule applies to a run from the **Moon** tool window, **Search Everywhere**, **Run Anything**, and the run icons in the files in `.moon/tasks/`. Before this change, the run used the first configuration in the list.

### Fixed

- The context menu item **Run '\<target\>'** shows the underscores in a task ID. Before this change, the menu showed `web:build_test` as `web:buildtest`, with an underlined letter.
- The run icons in the files in `.moon/tasks/` use the `include`, `exclude`, and `rename` settings in `workspace.inheritedTasks` of each project. If a project renames a global task, the icon of the global task key also runs the renamed task, for example `web:tsc`. If a project does not inherit a global task, the icon does not run the local task with the same ID.
- **Jump to Source** for a renamed inherited task opens the file in `.moon/tasks/` at the line of the global task key.

## [0.3.0] - 2026-10-26

### Added

- **Search Everywhere** finds moon tasks by the task ID, the project ID, or the description. The tasks are in the **All** tab, in the group "Moon Tasks". When you select a task, the plugin runs it with a run configuration.
- When you type `moon`, **Run Anything** shows `moon run <target>` for each moon task. A target has the form `<project>:<task>`. When you run `moon run <target>`, the plugin runs the target with a run configuration.
- **Run Anything** runs all other moon commands with the moon executable that the plugin finds, in the workspace root. An example is `moon query projects`. Thus these commands also operate when moon is not in `PATH`. The **Run** tool window shows the output. If the IDE project has no moon workspace, **Run Anything** runs moon commands in the usual way.
- The moon icon marks the moon tasks in the **Moon** tool window, in **Search Everywhere**, and in **Run Anything**. In the new UI, the icon is an outline with a light fill, the same as the other node icons. In the classic UI, the icon is solid. The moon run configurations also show this icon. The button of the **Moon** tool window shows a gray outline of the icon, the same as the other tool window buttons.
- **Search Everywhere** and **Run Anything** use the tasks that the plugin loaded. They also operate when the **Moon** tool window is closed. During a refresh, they use the tasks of the last successful load. Thus the results remain when you save a moon configuration file. Each time that you save the file, the plugin starts a refresh.
- A task name node in the **Moon** tool window has the actions **Run in N Projects** and **Run Affected in N Projects**. N is the number of projects in the node. Below a category node, the actions use only the projects of that category. The plugin gives the full list of targets to `moon run`. **Run Affected in N Projects** adds the option `--affected`. Thus moon runs only the tasks that the changed files affect.
- When you select two or more task nodes in the **Moon** tool window, the context menu has the action **Run N Tasks**. This action runs the selected tasks with one `moon run` command.
- A moon run configuration can contain more than one target. Put spaces between the targets. The option **Run only the affected tasks** adds `--affected` to the command.
- The task nodes and the project nodes in the **Moon** tool window have the action **Jump to Source**. Use the shortcut of **Jump to Source** (F4 or Cmd+Down) or the context menu. For a task, the IDE opens the configuration file of the project, for example `moon.yml`, or a file in `.moon/tasks/`. If the task is in more than one file, the IDE shows a list of the files. In a YAML file, the IDE shows the line of the task. In a file of a different format, and for a project, the IDE shows the first line.
- The **Category** selection in the **Group By** menu of the **Moon** tool window has the option **Tag**. The tree shows a node for each tag. A project with two tags is in the two tag nodes. The projects without tags are in the "(none)" node.
- Plugin suggestion: the plugin declares the npm package `@moonrepo/cli` in `package.json` for IDEs with the JavaScript plugin, for example WebStorm.
  **NOTE:** JetBrains did not approve this suggestion. Thus the IDE does not show it.

### Fixed

- During a refresh after a failed refresh, the toolbar of the **Moon** tool window continues to show the **Show Refresh Error** action. Before, the action was not available until the refresh completed, but the notification of the failure stayed open.

## [0.2.0] - 2026-10-22

### Added

- **Select Opened File** action in the toolbar of the **Moon** tool window. The action selects the project of the file in the editor and expands it. For a file in a nested project, the action selects the nested project. The action is available when the main group is **Project**.
- The tree of the **Moon** tool window refreshes automatically 1 second after a change to a `moon.yml` file or to a file in `.moon/`. Files in `.moon/cache/` do not cause a refresh. Changes from outside the IDE, for example from `git checkout`, also cause a refresh.

### Changed

- The **Group By** menu of the **Moon** tool window has two selections. The main group (**Project** or **Task Name**) sets the structure of the tree. Below it, **Category** (**None**, **Stack**, or **Layer**) adds a node for each value at the top of the tree. The projects without a value are in the "(none)" node.
- If the old setting is **Stack**, the plugin changes it to the category **Stack** and the main group **Project**.
- If a refresh fails after a successful load, the tree keeps the last tasks. A notification shows the message for the failure. While the tree shows old tasks, the toolbar shows the **Show Refresh Error** action with a warning icon.
- The **Moon** tool window has new error messages. They tell if the plugin cannot start moon or cannot read its output. They also tell if moon stops without an error text. If the plugin cannot start moon, the message has a link to the settings. For an unexpected error, the message refers to the IDE log.

## [0.1.0] - 2026-10-16

### Added

- **Moon** tool window with a tree of the projects and tasks of the moon workspace, and a **Refresh** action
- The plugin stops `moon query projects` if it does not complete in the time limit. The **Moon** tool window then shows a message and a link to the settings.
- The plugin finds the `moon` executable in `node_modules/.bin/` of the workspace, in the proto directories, and in `PATH`
- Settings page **Settings | Tools | Moon Explorer** with the path to the `moon` executable
- Setting for the time limit to load the tasks in **Settings | Tools | Moon Explorer**. The default value is 60 seconds. The time limit does not apply to the tasks that you run.
- Run configuration type **moon** that runs `moon run <target>`
- Run a task from the **Moon** tool window with a double-click, the **Enter** key, or the context menu. The context menu also has **Create Run Configuration**.
- **Group By** control in the toolbar of the **Moon** tool window. The tree puts the tasks into groups by project, by task name, or by `stack`. The plugin keeps the selected mode.
- Speed search in the tree of the **Moon** tool window. Select the tree. Then type text to find a task by its ID, its project, or its description.

[Unreleased]: https://github.com/artptr/moon-explorer/compare/0.8.0...HEAD
[0.8.0]: https://github.com/artptr/moon-explorer/compare/0.7.0...0.8.0
[0.7.0]: https://github.com/artptr/moon-explorer/compare/0.6.0...0.7.0
[0.6.0]: https://github.com/artptr/moon-explorer/compare/0.5.0...0.6.0
[0.5.0]: https://github.com/artptr/moon-explorer/compare/0.4.0...0.5.0
[0.4.0]: https://github.com/artptr/moon-explorer/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/artptr/moon-explorer/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/artptr/moon-explorer/compare/0.1.0...0.2.0
[0.1.0]: https://github.com/artptr/moon-explorer/commits/0.1.0

# Moon Explorer

[![JetBrains Marketplace](https://img.shields.io/jetbrains/plugin/v/35204-moon-explorer.svg?label=marketplace)](https://plugins.jetbrains.com/plugin/35204-moon-explorer)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/35204-moon-explorer.svg)](https://plugins.jetbrains.com/plugin/35204-moon-explorer)
[![Build](https://github.com/artptr/moon-explorer/actions/workflows/build.yml/badge.svg)](https://github.com/artptr/moon-explorer/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

**Find and run moon (moonrepo) tasks in your IDE.** Moon Explorer is a full IDE companion for [moon](https://moonrepo.dev), the monorepo build system and task runner from moonrepo. It works in IntelliJ IDEA, WebStorm, and every other IntelliJ-based JetBrains IDE.

Browse the projects and tasks in your monorepo, run any task in a couple of keystrokes, and edit `moon.yml` and `.moon/tasks/` knowing exactly which projects each change will touch. No terminal, no digging through YAML, no global installation of moon.

- **For everyday developers:** find a task by name or description and run it, even in a workspace you joined yesterday.
- **For workspace maintainers:** see inherited tasks, merges, and dependents right in the config files before you change a global task.

<p>
  <a href="https://plugins.jetbrains.com/plugin/35204-moon-explorer">
    <img src="https://img.shields.io/badge/Get%20from-JetBrains%20Marketplace-000000?style=for-the-badge&logo=jetbrains" alt="Get from JetBrains Marketplace">
  </a>
</p>

## Contents

- [Getting started](#getting-started)
- [Features](#features)
  - [Explore the workspace](#explore-the-workspace)
  - [Run tasks from anywhere](#run-tasks-from-anywhere)
  - [Understand task inheritance](#understand-task-inheritance)
  - [Validate configuration files](#validate-configuration-files)
  - [Works with your setup](#works-with-your-setup)
- [Settings](#settings)
- [Troubleshooting](#troubleshooting)
- [Privacy and error reports](#privacy-and-error-reports)
- [Coming from the moon VS Code extension?](#coming-from-the-moon-vs-code-extension)
- [Building from source](#building-from-source)
- [Contributing](#contributing)

## Getting started

**Requirements**

- Any IntelliJ-based IDE, version 2025.3 or later: IntelliJ IDEA, WebStorm, PyCharm, GoLand, RustRover, and the rest
- A moon v2 workspace (tested with moon 2.0.0 and later)
- The YAML plugin that comes bundled with the IDE, for the editor features. Everything else works without it.

**Install**

1. Open **Settings | Plugins | Marketplace**.
2. Search for **Moon Explorer** and click **Install**.

Or install it from the [JetBrains Marketplace page](https://plugins.jetbrains.com/plugin/35204-moon-explorer).

**First run**

1. Open the folder that contains your `.moon/` directory (or any folder inside the workspace).
2. Open the **Moon** tool window on the right side of the IDE. The plugin finds moon and loads the projects and tasks.
3. Double-click a task. It runs as a regular IDE run configuration, and its output appears in the **Run** tool window.

That's it. There's nothing to configure when moon is an npm dev dependency, a proto tool, or on your `PATH`.

## Features

### Explore the workspace

The **Moon** tool window shows the projects that have tasks, with their runnable tasks, as a tree.

- **Group the tree the way you think.** Group by project, or by task name to see every project that has a `lint` or a `build` task. Add an outer category by `stack`, `layer`, or tag to split frontend from backend, apps from libraries.
- **Pin the tasks you run every day.** Right-click one or more tasks and choose **Pin Task**. They show up in a **Pinned** node at the top of the tree in every grouping, and stay in their usual place too. Pins are personal (stored in the IDE workspace file). If a pinned task disappears from the workspace, for example after switching to an older branch, it stays pinned and grayed out until it comes back or you unpin it.
- **Type to search.** Select the tree and start typing to match task IDs, project IDs, and task descriptions.
- **Select Opened File** finds the project of the file in the editor, nested projects included. It's available when a local file is open and the tree is grouped by project.
- **Jump to Source** (F4 or Cmd+Down) opens the `moon.yml` of a project, or the exact line where a task is declared, including tasks inherited from `.moon/tasks/`.
- **Always up to date.** The tree refreshes about a second after you change a project configuration file (for example, `moon.yml`) or a configuration file in `.moon/` (except the cache), including changes from `git checkout` or other tools. If a checkout adds a new project directory, the IDE can miss its `moon.yml`; click **Refresh**. If a refresh fails, you keep the last good tree, and the **Show Refresh Error** button tells you what went wrong.
- Internal tasks stay hidden in the tree, the same as in `moon run`.

### Run tasks from anywhere

- **From the tree:** double-click or press Enter on a task. Select several tasks to run them in one `moon run` command.
- **Across projects:** on a task-name node, use **Run in N Projects** or **Run Affected in N Projects**. The second one adds `--affected`, so moon runs the task only where your changes matter.
- **From Search Everywhere** (double Shift): find a task by ID, project, or description and press Enter. The tool window doesn't even need to be open.
- **From Run Anything** (double Ctrl): type `moon` to get completion for the `moon run <project>:<task>` target of each task in the tree. Any other moon command works too, such as `moon check web`, `moon project-graph`, or `moon query projects`, with the moon executable the plugin found.
- **From the toolbar:** click **Execute Moon Task** in the **Moon** tool window to open **Run Anything** with `moon ` already typed, then pick a target.
- **From the editor:** task keys in `moon.yml` have run icons in the gutter. In `.moon/tasks/`, the icon runs the global task in every project that inherits it, only the affected ones, or one project you pick. Renames, includes, and excludes in `workspace.inheritedTasks` are respected.
- **Full run configurations.** Each run is a standard IDE run configuration of type **moon**. Right-click a task and choose **Edit '\<target\>' Settings...** to save it, share it, and adjust it:
  - several targets in one configuration, with completion of the loaded targets and a warning for unknown ones
  - **Run only affected tasks (--affected)**
  - **Run again without the cache (--force)**
  - arguments passed through to the task command, such as `moon run web:test -- src/app.test.ts`
  - environment variables
- **Debug Node.js tasks.** Choose **Debug** for a moon run configuration in the run toolbar or the gutter of `moon.yml`, or right-click a task in the tree and choose **Debug '\<target\>'**. The IDE attaches the JavaScript debugger to every Node.js process that moon starts, each on its own free port, so a breakpoint in a dev server just works. No `--inspect`, no **Attach to Process**. Notes:
  - Needs the JavaScript plugin and the JavaScript debugger plugin (both bundled in WebStorm and IntelliJ IDEA). Without them, the plugin works as before and **Debug** is not shown. Global tasks in `.moon/tasks/` have no **Debug** in the gutter; use the tree or a run configuration.
  - Debug adds `--force` by default, because a task that moon replays from the cache starts no process and never hits a breakpoint. `--force` also reruns the dependencies. Turn it off in the settings.
  - The debugger also attaches to the `node_modules/.bin/moon` launcher and to Node.js tasks in the dependencies, so the **Debug** tool window can list a few extra processes.
  - Only Node.js is supported for now.

### Understand task inheritance

Global tasks in `.moon/tasks/` change the tasks of many projects at once. Moon Explorer shows the effect right in the editor, so you can see the impact before you commit a change.

**In a file in `.moon/tasks/`:**

- A Code Vision hint at the top of the file: **Inherited by N projects**. Click it for the list, then click a project to open its configuration file.
- **Merged in N projects** on a global task that a project overrides or extends. Click the hint or the gutter icon for the list of projects. The icon's list also shows each project's non-default merge strategies, for example `web (args: prepend, deps: replace)`.
- **N dependents** on a global task that other tasks directly depend on. Click the hint for the list, grouped by target, then click an item to jump to the dependent task's key. This list also shows internal tasks. If `moon task-graph` fails, this hint is missing, and the other hints stay.

**In the `moon.yml` of a project:**

- **N inherited tasks** above the `tasks` key (or at the top of the file when there's no `tasks` key), so you can see what the project gets for free. Click it for the list of global tasks, grouped by local task, then click an item to open the global task in `.moon/tasks/`.
- **Merged with \<global file name\>** (for example, **Merged with all.yml**) on a local task that merges with a global one. The hint opens the list of global tasks. The gutter icon jumps to the global task, or opens the list when the task merges with several files or tasks.
- In `workspace.inheritedTasks`, completion suggests the global task IDs that the project can inherit, and **Go to Declaration** opens the global task (or a list, when several files have it).
- An inspection flags `include`, `exclude`, and `rename` entries that match no global task (a typo like `lnt`, for example), with a quick fix to remove them.

`moon.yml` and `moon.yaml` get their own **Moon** file type with the moon icon. JSON schemas still work for them. One side effect: **Search Everywhere** no longer lists the YAML keys of these files.

These editor features work with YAML configuration files. `moon.json` and the other formats get no run icons or hints, and **Jump to Source** opens them at the first line.

The task data comes from the moon CLI itself (`moon query projects` and `moon task-graph`). The plugin reads your configuration files to connect that data to the editor: to place the hints and icons, and to provide completion, navigation, and the inspection. It never guesses at inheritance rules, so what you see is what moon will run.

### Validate configuration files

Every moon configuration file gets its JSON schema automatically. No **Apply schema** banner, no manual mapping:

- `moon.yml` of each project
- `.moon/workspace.yml`, `.moon/toolchains.yml`, and `.moon/extensions.yml`
- every YAML or JSON file in `.moon/tasks/`, including subdirectories
- `template.yml` in each template directory that `moon templates` reports, even outside the workspace. Templates that moon keeps in `.moon/cache/` are skipped. For a template folder outside your IDE project, the IDE may hide the warnings

Unknown keys and wrong value types get a warning, and code completion suggests the keys. The JSON forms of these files (`moon.json`, `.moon/workspace.json`, and so on) get the same schemas.

The schemas come from `.moon/cache/schemas/`, so they match your moon version and work offline. moon writes them during `moon sync` and `moon run`. If they're missing, the plugin runs `moon sync config-schemas --force`. If that fails too, the IDE falls back to the schemas on moonrepo.dev, which needs a network connection and permission to download remote schemas. After the next load where the local files exist, the plugin switches back to them.

Schemas apply only to YAML and JSON (including JSONC). The IDE can't check TOML, HCL, or Pkl configuration files against a JSON schema.

In `.moon/toolchains.yml` and `.moon/extensions.yml`, moon's schemas accept any key as a toolchain or extension ID. So only wrong value types get a warning there, and completion offers only the fixed keys like `extends`.

Schemas need the bundled JSON plugin. The YAML plugin depends on it too, so disabling the JSON plugin also turns off the YAML editor features (run icons, hints, the **Moon** file type). The tool window, run configurations, Search Everywhere, and Run Anything keep working.

To find template folders, the plugin runs `moon templates --json` after each load. If your `generator.templates` setting points to a Git repository or an npm package, moon may go to the network for that.

### Works with your setup

- **Finds moon automatically.** It looks in `node_modules/.bin/` of the workspace first, then in proto, then on `PATH`. No global install needed.
- **Any IntelliJ-based JetBrains IDE.** It uses only the IntelliJ Platform. WebStorm and the JavaScript plugin are optional; the JavaScript plugin and the JavaScript debugger plugin add **Debug** for Node.js tasks.
- **Native IDE building blocks.** Tool windows, run configurations, Search Everywhere, Run Anything, Code Vision, inspections. Your shortcuts and habits carry over.
- **Works offline.** The plugin makes no network calls of its own and sends no telemetry. Two things can still reach the network: the IDE's schema fallback (only if you allow remote JSON schemas), and moon itself when your workspace uses remote templates.

## Settings

Open **Settings | Tools | Moon Explorer**, or click the gear in the **Moon** tool window toolbar.

| Setting | Default | What it does |
|---------|---------|--------------|
| Path to moon | empty (automatic search) | A path to use before the automatic search. A relative path starts at the workspace root. The page also shows which executable the plugin uses now, and warns if it isn't the one in the field. |
| Time limit to load tasks | 60 seconds | The limit for each moon command the plugin runs to load the tasks. It doesn't apply to tasks that you run. Raise it if moon downloads a toolchain on the first run. |
| Debug always runs without the cache (--force) | on | Debug adds `--force` to `moon run`, so moon doesn't replay a task from the cache and the debugger can stop in it. Turn it off if rebuilding the dependencies on every debug session is too slow. |

The editor features have the usual IDE switches:

- Code Vision hints: **Settings | Editor | Inlay Hints**
- The `workspace.inheritedTasks` inspection: **Settings | Editor | Inspections | Moon**

## Troubleshooting

**"The IDE project does not contain a moon workspace."**
The plugin looks for `.moon/` in the project directory and its parent directories. Open a folder inside the moon workspace.

**"Cannot find the moon executable."**
The message lists the locations the plugin checked, in addition to the directories in `PATH`. Install moon (for example `npm install -D @moonrepo/cli`), or set the path in the settings, then click **Refresh**.

**Loading times out.**
The first moon command in a fresh clone can take a while if moon installs a toolchain. Raise the time limit in the settings.

**A task runs with the wrong Node.js, or moon can't find Node.js.**
If you turned off **Include system environment variables** in a run configuration, add `PATH` to its environment variables. The npm package of moon uses `PATH` to find Node.js.

**A new task has no run icon or hint yet.**
The editor features use the tasks that the plugin loaded. They update after the next refresh, which happens about a second after you save the file. If the task is in a new project that a checkout added, click **Refresh**.

For anything else, [open an issue](https://github.com/artptr/moon-explorer/issues/new/choose).

## Privacy and error reports

Moon Explorer makes no network calls of its own and collects no telemetry. It reads only local data: the output of the moon CLI and your configuration files. The only network action it starts is the error report that you choose to send, as described below. moon itself can download a toolchain when the plugin runs it. If moon can't write its local JSON schemas, the IDE may download them from moonrepo.dev instead. And if `generator.templates` points to a Git repository or an npm package, `moon templates`, which the plugin runs after each refresh, may fetch those templates (see [Validate configuration files](#validate-configuration-files)).

If the plugin crashes or freezes the IDE, you can send a report to the maintainer: in the **IDE Internal Errors** dialog, click **Report to the Third-Party Plugin**.
Reports go to JetBrains Marketplace, and only with your consent: either you send each one yourself, or the IDE is set to **Send error reports to JetBrains automatically**.
A report holds the stack trace or thread dumps, plus the IDE and plugin versions. It helps a lot with freezes that only happen on your machine.

## Coming from the moon VS Code extension?

Here's where to find each feature of the official [moon console](https://marketplace.visualstudio.com/items?itemName=moonrepo.moon-console) extension (version 0.16.6) in Moon Explorer.
Some features live in the IDE itself rather than in the plugin.

| VS Code extension | Moon Explorer |
|-------------------|---------------|
| Project and task tree, grouped by `stack` and `layer` | The **Moon** tool window. Group by project or by task name, optionally inside `stack` or `layer` nodes (**Group By** menu). |
| Projects grouped by tag | **Group By \| Tag** |
| Language icon for each project | Not available |
| Type icon for each task | Not available |
| Task command shown in the tree | The tree shows the task description. Press **Jump to Source** (F4 or Cmd+Down) to see the task in its configuration file. |
| Internal tasks hidden from the tree | Hidden too |
| `moon.hideTasks` setting | Not available. Pin the tasks you use instead (**Pin Task** in the context menu of a task). |
| Run a task from the tree | Double-click the task. It runs as a regular IDE run configuration. |
| Run a target you type, like `web:build` | Type `moon run web:build` in **Run Anything** (double Ctrl), with target completion. Or find the task in **Search Everywhere** (double Shift). |
| Run `moon check` for a project | Type `moon check <project>` in **Run Anything** |
| Report of the last run | Not available. The **Run** tool window shows the output of each run. |
| Action, project, and task graphs | Type `moon action-graph`, `moon project-graph`, or `moon task-graph` in **Run Anything** |
| Validation of moon config files with JSON schemas | Automatic for `moon.yml`, the files in `.moon/`, and `template.yml`, using moon's local schemas. Works offline. See [Validate configuration files](#validate-configuration-files). |
| MCP server for AI agents | Not available in the plugin. Use `moon mcp`, or the IDE's own MCP server to start run configurations. |
| Tree updates when `moon.yml` or a file in `.moon/` changes | Automatic, about 1 second after a change to a project configuration file (for example, `moon.yml`) or a configuration file in `.moon/` (except the cache). If a checkout adds a new project directory, click **Refresh**. |
| Refresh command | The **Refresh** button in the tool window toolbar |
| Open a project's config file | Select a project or a task and press **Jump to Source** (F4 or Cmd+Down). This also opens files in `.moon/tasks/`. |
| `moon.binPath` setting | **Settings \| Tools \| Moon Explorer**. Usually you don't need it: the plugin finds moon in `node_modules/.bin/`, in proto, and on `PATH`. |
| `moon.logLevel` setting | No setting. Add `--log` to a command in **Run Anything**, like `moon --log debug run web:build`. |
| Command to open the settings | **Settings \| Tools \| Moon Explorer**, or the gear in the tool window toolbar |
| Several root folders in one window | One moon workspace for each IDE project |
| `moon.rootPrefixes` setting | No setting. The plugin looks for the workspace root in the project directory and its parent directories. |

And a few things Moon Explorer adds: grouping by task name, running a task across many projects at once, and inheritance, merge, and dependents hints in the config files.

Missing something you rely on? [Open a feature request](https://github.com/artptr/moon-explorer/issues/new?template=feature_request.yml).

## Building from source

You'll need JDK 17+ to launch Gradle; the build itself pulls in JDK 21 automatically.

```bash
./gradlew build      # compile and test
./gradlew runIde     # start a sandbox IDE with the plugin installed
```

More details live in [docs/development.md](docs/development.md), and the design is in [docs/architecture.md](docs/architecture.md).
See [CHANGELOG.md](CHANGELOG.md) for what changed in each release, and [docs/product/vision.md](docs/product/vision.md) for where the project is headed.

## Contributing

Bug reports, feature requests, and pull requests are all welcome, from people and from AI agents working on their behalf.
Start with [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md).

A heads-up: the technical docs in this repo are written in
[ASD-STE100 Simplified Technical English](docs/ste/guide.md).
This README is the exception: it's meant to be a friendly front door.

## License

[Apache License 2.0](LICENSE)

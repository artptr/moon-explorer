# 0007. Put the settings package below the model layer

- Status: Proposed
- Date: 2026-12-16

## Context

Issue [#180](https://github.com/artptr/moon-explorer/issues/180) found a dependency cycle between the packages `model` and `settings`:

- `settings.MoonSettings` used `model.TaskCategory` and `model.TaskGrouping`.
- `settings.MoonSettingsConfigurable` called `model.MoonTasksService.refresh()` after Apply.
- `model.MoonTasksService` uses `settings.MoonSettings` for the time limit, and `settings.MoonExecutableService` to find the `moon` executable.

`TaskCategory` and `TaskGrouping` control the structure of the tree of the **Moon** tool window. They are not data of the workspace. But they were in the package `model`.

[architecture.md](../architecture.md) did not give the position of `settings` in the layers.

These packages use `settings`:

- `model`: the time limit and the `moon` executable for a load.
- `run`: the `moon` executable and the workspace root of the last successful load.
- `ui`: the state of the tree, the pinned tasks, and the link to the settings page.

`settings` uses only `cli` and the root package of the plugin. `MoonExecutableService` finds the `moon` executable with `cli.MoonExecutableLocator`.

## Options

### Option 1: Put `settings` below `model`

`settings` does not use `model`, `run`, or `ui`. The tree types move to `settings`. The settings page sends a message on a topic of the message bus after Apply. A listener in `model` gets the message and loads the tasks again.

- Good: `model` and `run` can continue to read the settings directly.
- Good: The settings page does not know which services use the settings.
- Bad: The tree types are not in the package `ui`, which uses them.

### Option 2: Put `settings` above `model`

`model` does not use `settings`. The callers give the time limit and the executable to `MoonTasksService`.

- Good: `model` has no dependency on the saved settings.
- Bad: `MoonTasksService` starts loads from many locations: the startup activity, the file listener, and the actions. Each location must read the settings and give them to the service.
- Bad: `MoonExecutableService` keeps the result of the last successful load. `model` writes this result. Thus `MoonExecutableService` must also move to `model`.

### Option 3: Put the tree types in `ui`

`TaskCategory` and `TaskGrouping` move to `ui`.

- Bad: `MoonSettings` keeps the tree types. Thus `settings` uses `ui`, and `ui` uses `settings`. This is a new cycle.

## Decision

Use option 1. The package `settings` is a layer between `model` and `cli`. It uses only `cli` and the root package of the plugin.

## Consequences

- The layers are `ui`, `model`, `settings`, and `cli`. Each layer uses only the layers below it. `run` uses `model`, `settings`, and `cli`.
- `settings.TaskCategory` and `settings.TaskGrouping` are the state of the tree view. The function `ui.valuesFor` gives the values of a project for a category. This function uses `model.MoonProject`. Thus it is in `ui`.
- `settings.MoonSettingsListener` is the topic of the settings changes. `model.MoonSettingsChangeListener` loads the tasks again. `plugin.xml` registers it in `projectListeners`.
- The names of the values of `TaskCategory` and `TaskGrouping` did not change. Thus the plugin can continue to read the workspace files of the users.
- The compiler does not find a dependency cycle between packages. Thus the test `LayerBoundaryTest` has a table of the packages that each package can use. It finds a use of a package that is not in the table, in all packages of the plugin. It ignores comments, because a KDoc link does not load a class.

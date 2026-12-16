package io.github.artptr.moonexplorer.settings

// These types are the state of the tree view, not data of the workspace. [MoonSettings] keeps them in the workspace file.
// Thus they are in this package, and the package `settings` does not use the package `model`. Refer to ADR 0007.
// Do not change the names of the values. The workspace file contains the names.

/** The main group of the tree of the Moon tool window. It controls the structure in each [TaskCategory] node. */
enum class TaskGrouping {
    /** Each project node contains its tasks. */
    PROJECT,

    /** Each task name node contains the tasks with that name. The tree shows the project of each task. */
    TASK_NAME,
}

/**
 * The category of the tree of the Moon tool window. If the category is not [NONE], the tree has a node for each value at the top.
 * Each value node contains the [TaskGrouping] nodes of its projects. The function `ui.valuesFor` gives the values of a project.
 */
enum class TaskCategory {
    /** The tree has no category nodes. */
    NONE,

    /** A node for each `stack` value. */
    STACK,

    /** A node for each `layer` value. */
    LAYER,

    /** A node for each tag. A project with more than one tag is in more than one node. */
    TAG,
}

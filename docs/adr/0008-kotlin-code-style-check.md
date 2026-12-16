# 0008. Use ktlint to do a check of the Kotlin code style

- Status: Proposed
- Date: 2026-12-16

## Context

Issue [#34](https://github.com/artptr/moon-explorer/issues/34) records that no tool does a check of the Kotlin code style.
The repository has an `.editorconfig` file, but each contributor and each agent uses a different style.
Reviews must find style problems manually.

The tool must obey these conditions:

- `./gradlew check` runs the tool. The `Build` workflow runs `./gradlew check` on Linux and on Windows.
- The tool reads Kotlin 2.5. The build uses the Kotlin Gradle plugin 2.5.
- The tool operates with the Gradle configuration cache. `gradle.properties` turns on the configuration cache.
- The tool corrects most problems automatically.
- The style of the tool agrees with the IntelliJ IDEA formatter. Most contributors write the code in IntelliJ IDEA.

A new tool is a new dependency. Thus `AGENTS.md`, rule 9, makes this ADR necessary.

## Options

### Option 1: ktlint with the ktlint Gradle plugin

ktlint is a linter and formatter for the Kotlin code style. The Gradle plugin `org.jlleitschuh.gradle.ktlint` adds the tasks `ktlintCheck` and `ktlintFormat`. The task `check` runs `ktlintCheck`.

- Good: ktlint reads its settings from `.editorconfig`. IntelliJ IDEA reads the same file. Thus the IDE and the check use one set of settings.
- Good: The code style `intellij_idea` agrees with the IntelliJ IDEA formatter.
- Good: `ktlintFormat` corrects most problems.
- Good: The Gradle plugin examines the source sets and the Gradle scripts (`*.gradle.kts`). It can use a baseline file.
- Good: ktlint 2.0 uses the Kotlin Analysis API. It reads the Kotlin 2.5 syntax.
- Bad: The default ktlint version of the Gradle plugin is 1.8.0. This version cannot read all Kotlin 2.5 syntax. Thus `build.gradle.kts` sets the ktlint version. Dependabot does not update this version.
- Bad: Some rules of the `intellij_idea` style find problems that the IntelliJ IDEA formatter does not change. Refer to the consequences.

### Option 2: ktlint with the Spotless Gradle plugin

Spotless is a Gradle plugin that runs formatters, for example ktlint. The task `check` runs `spotlessCheck`.

- Good: Spotless can also do a check of other file types.
- Bad: Spotless 8.12 cannot run ktlint 2.0. ktlint 2.0 has new Maven coordinates.
- Bad: Spotless has no baseline file. It has `ratchetFrom`, which examines only the files that changed after a Git commit.

### Option 3: detekt

detekt is a static analysis tool for Kotlin. It finds code smells, functions that have too many branches, and possible bugs. Its rule set `formatting` runs ktlint rules.

- Good: detekt finds more than style problems.
- Bad: detekt 1.23 uses the Kotlin compiler 2.0. It cannot read all Kotlin 2.5 syntax.
- Bad: detekt 2.0 is an alpha version.
- Bad: The rule set `formatting` contains an old ktlint version.
- Bad: The rules for code smells are a different decision. They are not in the scope of issue #34.

### Option 4: The IntelliJ IDEA formatter in a Gradle task

The IntelliJ IDEA command-line formatter (`idea format -dry`) does a check of the files with the code style of the IDE.

- Good: The check and the IDE use the same formatter.
- Bad: The IntelliJ Platform Gradle Plugin has no task for the formatter. A new task in `build.gradle.kts` must start the IDE without a user interface.
- Bad: The task needs a full IDE. Thus the check is slow, and the CI jobs must download the IDE or keep it in a cache.

## Decision

Use option 1. The Gradle plugin `org.jlleitschuh.gradle.ktlint` runs ktlint 2.0 with the code style `intellij_idea`. The settings are in `.editorconfig`.

## Consequences

- `./gradlew check` and `./gradlew build` fail if the Kotlin code does not obey the style. The `Test` jobs of the `Build` workflow run `./gradlew check`. Thus the workflow does the check on Linux and on Windows.
- `./gradlew ktlintFormat` corrects most problems. Refer to [development.md](../development.md), section 2.1.
- The current code obeys the style. Thus the repository has no baseline file.
- `.editorconfig` turns off the rules `function-signature` and `class-signature`. The code has no line length limit. Without a limit, these rules put long function signatures and their body on one line. The IntelliJ IDEA formatter does not make this change.
- The code does not use wildcard imports. The settings in `.editorconfig` prevent wildcard imports in IntelliJ IDEA. Thus **Code | Optimize Imports** and ktlint give the same result.
- Dependabot updates the Gradle plugin, but not the ktlint version in `build.gradle.kts`. Refer to [development.md](../development.md), section 7.1.
- A newer ktlint version can add rules or change rules. Then `./gradlew check` can fail after an update. Run `./gradlew ktlintFormat`. Then do a review of the changes.

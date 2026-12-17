package io.github.artptr.moonexplorer.settings

import com.intellij.icons.AllIcons
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.asContextElement
import com.intellij.openapi.components.service
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundSearchableConfigurable
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.COLUMNS_TINY
import com.intellij.ui.dsl.builder.MAX_LINE_LENGTH_WORD_WRAP
import com.intellij.ui.dsl.builder.RightGap
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.SystemProperties
import com.intellij.util.concurrency.ThreadingAssertions
import com.intellij.util.ui.JBUI
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.cli.MoonExecutableLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.nio.file.Path
import javax.swing.Icon
import javax.swing.event.DocumentEvent
import kotlin.time.Duration.Companion.milliseconds

/** The settings page Settings | Tools | Moon Explorer. */
class MoonSettingsConfigurable(private val project: Project) : BoundSearchableConfigurable(
    MoonExplorerBundle.message("settings.displayName"),
    "",
    ID,
) {

    private val settings = project.service<MoonSettings>()

    /**
     * Shows the executable that the plugin uses, a warning, or an error. Refer to [FoundStatus].
     * The user can select and copy the text. A long path does not make the page wider. The tooltip shows the full text.
     * The layout uses the minimum size and the preferred size. Thus the label sets a limit for the two widths.
     * If the page is narrower than the text, the label cuts the end of the text.
     */
    internal val foundLabel: JBLabel = object : JBLabel() {
        override fun getPreferredSize(): Dimension = super.getPreferredSize().also { it.width = minOf(it.width, JBUI.scale(MAX_FOUND_WIDTH)) }

        override fun getMinimumSize(): Dimension = super.getMinimumSize().also { it.width = minOf(it.width, JBUI.scale(MIN_FOUND_WIDTH)) }
    }.setCopyable(true)

    /** The field with the path to moon. */
    private lateinit var pathField: TextFieldWithBrowseButton

    /** The time limit to load the tasks, in seconds. */
    internal lateinit var timeoutField: JBTextField
        private set

    /** The option that adds --force to the command of the Debug action. Refer to [MoonSettings.debugWithoutCache]. */
    internal lateinit var debugWithoutCacheCheckBox: JBCheckBox
        private set

    private var searchJob: Job? = null

    override fun createPanel(): DialogPanel = panel {
        group(MoonExplorerBundle.message("settings.group.executable")) {
            row(MoonExplorerBundle.message("settings.executablePath.label")) {
                textFieldWithBrowseButton(
                    FileChooserDescriptorFactory.singleFile()
                        .withTitle(MoonExplorerBundle.message("settings.executablePath.chooserTitle")),
                    project,
                )
                    .bindText(settings::executablePath)
                    .align(AlignX.FILL)
                    .resizableColumn()
                    .comment(MoonExplorerBundle.message("settings.executablePath.comment"))
                    .validationOnInput { field -> pathError(field.text)?.let { error(it) } }
                    .applyToComponent {
                        pathField = this
                        // Find moon again when the user changes the path. Thus the page shows the result before Apply.
                        textField.document.addDocumentListener(object : DocumentAdapter() {
                            override fun textChanged(e: DocumentEvent) {
                                updateFoundPath(text)
                            }
                        })
                    }
                contextHelp(MoonExplorerBundle.message("settings.executablePath.help"))
            }
            row {
                cell(foundLabel).align(AlignX.FILL)
            }
        }
        group(MoonExplorerBundle.message("settings.group.loading")) {
            row(MoonExplorerBundle.message("settings.timeout.label")) {
                // The field is a text field, not intTextField or a spinner. Thus the page shows only one error text, and accepts spaces around the number.
                timeoutField = textField()
                    .bindText(
                        { settings.timeoutSeconds.toString() },
                        { text -> MoonSettings.parseTimeoutSeconds(text)?.let { settings.timeoutSeconds = it } },
                    )
                    .columns(COLUMNS_TINY)
                    .gap(RightGap.SMALL)
                    .validationOnInput { field -> timeoutError(field.text)?.let { error(it) } }
                    .component
                label(MoonExplorerBundle.message("settings.timeout.unit"))
                contextHelp(MoonExplorerBundle.message("settings.timeout.help", MoonSettings.DEFAULT_TIMEOUT_SECONDS.toString()))
            }.rowComment(MoonExplorerBundle.message("settings.timeout.comment"))
        }
        group(MoonExplorerBundle.message("settings.group.debugging")) {
            row {
                val debugCheckBox = checkBox(MoonExplorerBundle.message("settings.debugWithoutCache.label"))
                    .bindSelected(settings::debugWithoutCache)
                    .comment(debugComment(), MAX_LINE_LENGTH_WORD_WRAP)
                debugWithoutCacheCheckBox = debugCheckBox.component
            }
        }
    }

    /**
     * Gives the comment of the debug option. The Debug action needs the JavaScript plugin and the JavaScript debugger plugin.
     * Refer to docs/adr/0009-javascript-plugin-optional-dependency.md. If one of them is not loaded, the comment tells about the plugins.
     */
    private fun debugComment(): String = debugComment { id -> PluginManagerCore.isLoaded(PluginId.getId(id)) }

    /**
     * Gives the error text for the path [text], or null if the text is empty or a valid path.
     * The function does only a check of the text. It does not read files. Thus it can run on the EDT.
     */
    private fun pathError(text: String): String? {
        val trimmed = text.trim()
        val valid = trimmed.isEmpty() || MoonExecutableLocator.toPath(trimmed, Path.of(SystemProperties.getUserHome())) != null
        return if (valid) null else MoonExplorerBundle.message("settings.executablePath.invalid")
    }

    /** Gives the error text for the time limit [text], or null if the value is correct. */
    private fun timeoutError(text: String): String? =
        if (MoonSettings.parseTimeoutSeconds(text) == null) {
            // Give strings, not numbers. The message format writes the number 86400 as "86,400".
            val range = MoonSettings.TIMEOUT_RANGE
            MoonExplorerBundle.message("settings.timeout.invalid", range.first.toString(), range.last.toString())
        } else {
            null
        }

    override fun reset() {
        super.reset()
        updateFoundPath(settings.executablePath)
    }

    override fun apply() {
        // The platform does not run the validations of the panel before it calls `apply`.
        // Thus this function does a check of the path and of the time limit.
        pathError(pathField.text)?.let { throw ConfigurationException(it) }
        timeoutError(timeoutField.text)?.let { throw ConfigurationException(it) }
        val changed = isModified
        super.apply()
        // Show the saved value, for example "120" for " 120 ". Then the page is not modified after apply.
        timeoutField.text = settings.timeoutSeconds.toString()
        // Tell the listeners about the new settings. `model.MoonSettingsChangeListener` loads the tasks again.
        if (changed) project.messageBus.syncPublisher(MoonSettingsListener.TOPIC).settingsChanged()
    }

    /**
     * Finds moon on a background thread with [settingsPath], and shows the result. Call this function on the EDT.
     * The function waits [delayMillis] before the search. A new call cancels the previous search.
     * Thus the page does not examine the files after each key that the user pushes.
     */
    internal fun updateFoundPath(settingsPath: String, delayMillis: Long = SEARCH_DELAY_MILLIS): Job {
        // The check of searchJob in the search below is correct only if all calls run on the EDT.
        ThreadingAssertions.assertEventDispatchThread()
        searchJob?.cancel()
        showStatus(FoundStatus.searching())
        val service = project.service<MoonExecutableService>()
        return service.scope.launch(Dispatchers.IO) {
            delay(delayMillis.milliseconds)
            val check = service.check(settingsPath)
            val status = FoundStatus.of(settingsPath, check)
            val search = coroutineContext.job
            // The settings dialog is modal. Thus the update must run in any modality state.
            withContext(Dispatchers.EDT + ModalityState.any().asContextElement()) {
                // A newer search or the close of the page cancels this search. Then the result is not current.
                // This block and updateFoundPath run on the EDT. Thus searchJob has its value when this block runs.
                if (!isActive || searchJob !== search) return@withContext
                showStatus(status)
            }
        }.also { searchJob = it }
    }

    private fun showStatus(status: FoundStatus) {
        foundLabel.text = status.text
        foundLabel.icon = status.level.icon
        foundLabel.toolTipText = status.text
    }

    override fun disposeUIResources() {
        searchJob?.cancel()
        searchJob = null
        super.disposeUIResources()
    }

    /** The importance of a [FoundStatus]. [icon] is the icon in front of the text, or null. */
    internal enum class Level(val icon: Icon?) {
        INFO(null),
        WARNING(AllIcons.General.Warning),
        ERROR(AllIcons.General.Error),
    }

    /** The text and the [level] that the page shows below the path field. */
    internal data class FoundStatus(val text: String, val level: Level) {
        companion object {
            /** The status during the search. */
            fun searching() = FoundStatus(MoonExplorerBundle.message("settings.found.searching"), Level.INFO)

            /**
             * Gives the status for the search result [check] of the field text [settingsPath]:
             *
             * - The plugin uses the path from the field, or the field is empty and the plugin found moon: the path, without an icon.
             * - The field is not empty, but the plugin uses a different executable: a warning. Then the user knows that the field has no effect.
             * - The plugin cannot find moon: an error.
             */
            fun of(settingsPath: String, check: MoonExecutableCheck): FoundStatus {
                val executable = check.search.executable
                val fieldIsEmpty = settingsPath.isBlank()
                return when {
                    executable == null && fieldIsEmpty -> FoundStatus(MoonExplorerBundle.message("settings.found.notFound"), Level.ERROR)

                    // The plugin cannot resolve the text: it is not a valid path, or it is relative and the project has no workspace root.
                    // Then the plugin did not examine a file. Thus the text does not tell that the file is not an executable.
                    check.configured == null && executable == null ->
                        FoundStatus(MoonExplorerBundle.message("settings.found.unusablePathNotFound"), Level.ERROR)

                    executable == null -> FoundStatus(MoonExplorerBundle.message("settings.found.pathNotFound"), Level.ERROR)

                    fieldIsEmpty || executable == check.configured ->
                        FoundStatus(MoonExplorerBundle.message("settings.found.uses", executable.toString()), Level.INFO)

                    check.configured == null ->
                        FoundStatus(MoonExplorerBundle.message("settings.found.unusablePath", executable.toString()), Level.WARNING)

                    else -> FoundStatus(MoonExplorerBundle.message("settings.found.otherExecutable", executable.toString()), Level.WARNING)
                }
            }
        }
    }

    companion object {
        const val ID = "io.github.artptr.moonexplorer.settings"

        /** Opens this settings page for [project]. */
        fun show(project: Project) {
            ShowSettingsUtil.getInstance().showSettingsDialog(project, MoonSettingsConfigurable::class.java)
        }

        private const val SEARCH_DELAY_MILLIS = 300L

        /** Gives the comment of the debug option. [isLoaded] gives true if the IDE loaded the plugin with the ID. Tests give [isLoaded]. */
        internal fun debugComment(isLoaded: (String) -> Boolean): String = if (DEBUG_PLUGIN_IDS.all(isLoaded)) {
            MoonExplorerBundle.message("settings.debugWithoutCache.comment")
        } else {
            MoonExplorerBundle.message("settings.debugWithoutCache.commentNoDebug")
        }

        /** The IDs of the plugins that the Debug action needs: the JavaScript plugin and the JavaScript debugger plugin. */
        private val DEBUG_PLUGIN_IDS = listOf("JavaScript", "JavaScriptDebugger")

        /** The maximum preferred width of [foundLabel], before the scale of the screen. */
        private const val MAX_FOUND_WIDTH = 560

        /** The maximum minimum width of [foundLabel], before the scale of the screen. */
        private const val MIN_FOUND_WIDTH = 200
    }
}

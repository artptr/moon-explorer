package io.github.artptr.moonexplorer.settings

import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.asContextElement
import com.intellij.openapi.components.service
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundSearchableConfigurable
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.COLUMNS_MEDIUM
import com.intellij.ui.dsl.builder.COLUMNS_SHORT
import com.intellij.ui.dsl.builder.LabelPosition
import com.intellij.ui.dsl.builder.MAX_LINE_LENGTH_WORD_WRAP
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.SystemProperties
import com.intellij.util.concurrency.ThreadingAssertions
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.cli.MoonExecutableLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path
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
     * Shows the path of the executable that the plugin found. The field is read-only.
     * A text field with a fixed minimum width does not make the page wider if the path is long.
     */
    internal lateinit var foundField: JBTextField
        private set

    /** The time limit to load the tasks, in seconds. */
    internal lateinit var timeoutField: JBTextField
        private set

    /** The option that adds --force to the command of the Debug action. Refer to [MoonSettings.debugWithoutCache]. */
    internal lateinit var debugWithoutCacheCheckBox: JBCheckBox
        private set

    private var searchJob: Job? = null

    override fun createPanel(): DialogPanel = panel {
        // The labels are above the fields. Thus each field can use the full width of the page.
        row {
            textFieldWithBrowseButton(
                FileChooserDescriptorFactory.singleFile()
                    .withTitle(MoonExplorerBundle.message("settings.executablePath.chooserTitle")),
                project,
            )
                .label(MoonExplorerBundle.message("settings.executablePath.label"), LabelPosition.TOP)
                .bindText(settings::executablePath)
                .columns(COLUMNS_MEDIUM)
                .align(AlignX.FILL)
                .comment(MoonExplorerBundle.message("settings.executablePath.comment"), MAX_LINE_LENGTH_WORD_WRAP)
                .validationOnInput { field ->
                    // Do only a check of the text here. This function runs on the EDT, thus it must not read files.
                    val text = field.text.trim()
                    if (text.isNotEmpty() && MoonExecutableLocator.toPath(text, Path.of(SystemProperties.getUserHome())) == null) {
                        error(MoonExplorerBundle.message("settings.executablePath.invalid"))
                    } else {
                        null
                    }
                }
                .applyToComponent {
                    // Find moon again when the user changes the path. Thus the page shows the result before Apply.
                    textField.document.addDocumentListener(object : DocumentAdapter() {
                        override fun textChanged(e: DocumentEvent) {
                            updateFoundPath(text)
                        }
                    })
                }
        }
        row {
            foundField = textField()
                .label(MoonExplorerBundle.message("settings.found.label"), LabelPosition.TOP)
                .columns(COLUMNS_MEDIUM)
                .align(AlignX.FILL)
                .applyToComponent { isEditable = false }
                .component
        }
        row {
            timeoutField = textField()
                .label(MoonExplorerBundle.message("settings.timeout.label"), LabelPosition.TOP)
                .bindText(
                    { settings.timeoutSeconds.toString() },
                    { text -> MoonSettings.parseTimeoutSeconds(text)?.let { settings.timeoutSeconds = it } },
                )
                .columns(COLUMNS_SHORT)
                .comment(
                    MoonExplorerBundle.message("settings.timeout.comment", MoonSettings.DEFAULT_TIMEOUT_SECONDS.toString()),
                    MAX_LINE_LENGTH_WORD_WRAP,
                )
                .validationOnInput { field -> timeoutError(field.text)?.let { error(it) } }
                .component
        }
        row {
            debugWithoutCacheCheckBox = checkBox(MoonExplorerBundle.message("settings.debugWithoutCache.label"))
                .bindSelected(settings::debugWithoutCache)
                .comment(MoonExplorerBundle.message("settings.debugWithoutCache.comment"), MAX_LINE_LENGTH_WORD_WRAP)
                .component
        }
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
        // Thus this function does a check of the time limit.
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
        foundField.text = MoonExplorerBundle.message("settings.found.searching")
        val service = project.service<MoonExecutableService>()
        return service.scope.launch(Dispatchers.IO) {
            delay(delayMillis.milliseconds)
            val executable = service.find(settingsPath).executable
            val search = coroutineContext.job
            // The settings dialog is modal. Thus the update must run in any modality state.
            withContext(Dispatchers.EDT + ModalityState.any().asContextElement()) {
                // A newer search or the close of the page cancels this search. Then the result is not current.
                // This block and updateFoundPath run on the EDT. Thus searchJob has its value when this block runs.
                if (!isActive || searchJob !== search) return@withContext
                foundField.text = executable?.toString() ?: MoonExplorerBundle.message("settings.found.notFound")
            }
        }.also { searchJob = it }
    }

    override fun disposeUIResources() {
        searchJob?.cancel()
        searchJob = null
        super.disposeUIResources()
    }

    companion object {
        const val ID = "io.github.artptr.moonexplorer.settings"

        /** Opens this settings page for [project]. */
        fun show(project: Project) {
            ShowSettingsUtil.getInstance().showSettingsDialog(project, MoonSettingsConfigurable::class.java)
        }

        private const val SEARCH_DELAY_MILLIS = 300L
    }
}

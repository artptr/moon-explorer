package io.github.artptr.moonexplorer.run

import com.intellij.codeInsight.AutoPopupController
import com.intellij.execution.configuration.EnvironmentVariablesTextFieldWithBrowseButton
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.ui.RawCommandLineEditor
import com.intellij.ui.TextFieldWithAutoCompletion
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.model.MoonTask
import javax.swing.JComponent

/** The editor of a moon run configuration in Run | Edit Configurations. */
class MoonRunConfigurationEditor(project: Project) : SettingsEditor<MoonRunConfiguration>() {

    /** The task targets. The field completes the targets of the loaded tasks. Refer to [MoonTargetCompletionProvider]. */
    internal val targetField = TextFieldWithAutoCompletion<MoonTask>(project, MoonTargetCompletionProvider(project), false, "").apply {
        setPlaceholder(MoonExplorerBundle.message("run.configuration.target.placeholder"))
        setShowPlaceholderWhenFocused(true)
        addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                if (isTypedTargetCharacter(event)) editor?.let { AutoPopupController.getInstance(project).scheduleAutoPopup(it) }
            }
        })
    }

    /**
     * Gives true if the user typed one character of a target in [targetField]. Then the field shows the completion list.
     * The platform does not show the list after a character that is not part of a word, for example the `:` in `web:`. Thus the editor shows it.
     * The function gives false for a space, for text that the field gets from the configuration, and for a target that the completion inserts.
     */
    private fun isTypedTargetCharacter(event: DocumentEvent): Boolean {
        if (event.oldLength != 0 || event.newLength != 1 || event.newFragment.isBlank()) return false
        return targetField.editor?.contentComponent?.hasFocus() == true
    }

    internal val argumentsField = RawCommandLineEditor()

    internal val environmentField = EnvironmentVariablesTextFieldWithBrowseButton()

    internal val affectedCheckBox = JBCheckBox(MoonExplorerBundle.message("run.configuration.affected.label"))

    internal val forceCheckBox = JBCheckBox(MoonExplorerBundle.message("run.configuration.force.label"))

    override fun resetEditorFrom(configuration: MoonRunConfiguration) {
        targetField.text = configuration.target
        argumentsField.text = configuration.arguments
        environmentField.data = configuration.environmentVariables
        affectedCheckBox.isSelected = configuration.affected
        forceCheckBox.isSelected = configuration.force
    }

    override fun applyEditorTo(configuration: MoonRunConfiguration) {
        configuration.target = targetField.text
        configuration.arguments = argumentsField.text
        configuration.environmentVariables = environmentField.data
        configuration.affected = affectedCheckBox.isSelected
        configuration.force = forceCheckBox.isSelected
    }

    override fun createEditor(): JComponent = panel {
        row(MoonExplorerBundle.message("run.configuration.target.label")) {
            cell(targetField)
                .align(AlignX.FILL)
                .comment(MoonExplorerBundle.message("run.configuration.target.comment"))
        }
        // The two moon options are near the targets, because they change which tasks moon runs.
        row {
            cell(affectedCheckBox)
                .comment(MoonExplorerBundle.message("run.configuration.affected.comment"))
        }
        row {
            // A nested panel keeps the check box and the help icon out of the columns of the labels and the fields.
            panel {
                row {
                    cell(forceCheckBox)
                        .comment(MoonExplorerBundle.message("run.configuration.force.comment"))
                    contextHelp(MoonExplorerBundle.message("run.configuration.force.help"))
                }
            }
        }
        row(MoonExplorerBundle.message("run.configuration.arguments.label")) {
            cell(argumentsField)
                .align(AlignX.FILL)
                .comment(MoonExplorerBundle.message("run.configuration.arguments.comment"))
        }
        row(MoonExplorerBundle.message("run.configuration.environment.label")) {
            cell(environmentField)
                .align(AlignX.FILL)
                .resizableColumn()
            contextHelp(MoonExplorerBundle.message("run.configuration.environment.help"))
        }
    }
}

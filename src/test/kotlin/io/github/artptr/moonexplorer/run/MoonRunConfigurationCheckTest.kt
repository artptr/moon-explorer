package io.github.artptr.moonexplorer.run

import com.intellij.codeInsight.completion.CompletionType
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.configurations.RuntimeConfigurationWarning
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiDocumentManager
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.loadFailed
import io.github.artptr.moonexplorer.model.loadRecorded
import io.github.artptr.moonexplorer.testData.TestData
import org.junit.Assert

/** The checks and the completion of the targets. They use the tasks that [io.github.artptr.moonexplorer.model.MoonTasksService] loaded. */
class MoonRunConfigurationCheckTest : MoonTasksServiceTestCase() {

    private fun configuration(target: String): MoonRunConfiguration {
        val factory = MoonRunConfigurationType.getInstance().factory
        return (factory.createTemplateConfiguration(project) as MoonRunConfiguration).also { it.target = target }
    }

    fun testUnknownTargetIsAWarning() {
        service.loadRecorded()
        val e = Assert.assertThrows(RuntimeConfigurationWarning::class.java) { configuration("web:build web:biuld nope:lint").checkConfiguration() }
        assertEquals(MoonExplorerBundle.message("run.configuration.warning.unknownTargets", "web:biuld nope:lint"), e.message)
    }

    fun testKnownTargetsAreValid() {
        service.loadRecorded()
        configuration("web:build api:audit").checkConfiguration()
    }

    fun testTargetScopesAreNotChecked() {
        service.loadRecorded()
        configuration(":build ^:build ~:build #frontend:build build").checkConfiguration()
    }

    fun testNoWarningBeforeTheTasksAreLoaded() {
        // prepareForTests removes the state of the last test. No load is complete. Thus the plugin cannot know the targets.
        configuration("web:biuld").checkConfiguration()
        service.loadFailed("cannot load")
        configuration("web:biuld").checkConfiguration()
    }

    fun testNoTargetIsStillAnError() {
        service.loadRecorded()
        assertThrows(RuntimeConfigurationError::class.java) { configuration(" ").checkConfiguration() }
    }

    fun testUnknownTargetsGivesEachTargetOneTime() {
        val tasks = TestData.recordedTasks()
        assertEquals(listOf("web:biuld"), unknownTargets(listOf("web:biuld", "web:build", "web:biuld"), tasks))
        assertEmpty(unknownTargets(listOf("web:", ":", "#tag:build", "^:lint", "~:lint", ":lint"), tasks))
    }

    fun testScopedProjectAliasIsNotChecked() {
        service.loadRecorded()
        // moon makes the alias from the name in package.json. The loaded tasks contain only the project IDs.
        configuration("@scope/web:build").checkConfiguration()
    }

    fun testCompletionShowsTheDescriptionAndSortsTheTargets() {
        service.loadRecorded()
        val provider = MoonTargetCompletionProvider(project)
        val items = provider.getItems("", false, null).toList()
        assertEquals(items.sortedWith(provider), items)
        val build = items.single { it.target == "web:build" }
        assertEquals("Make the production bundle.", provider.getTypeText(build))
        assertEquals("web:build", provider.getLookupString(build))
    }

    fun testCompletionGivesTheLoadedTargets() {
        service.loadRecorded()
        val provider = MoonTargetCompletionProvider(project)
        val items = provider.getItems("", false, null).map { it.target }
        assertSameElements(items, TestData.recordedTasks().allTasks.map { it.target })
    }

    fun testCompletionIsEmptyBeforeTheTasksAreLoaded() {
        assertEmpty(MoonTargetCompletionProvider(project).getItems("", false, null))
    }

    fun testCompletionReplacesOnlyTheWordAtTheCaret() {
        service.loadRecorded()
        val editor = MoonRunConfigurationEditor(project)
        try {
            editor.component
            val field = editor.targetField
            field.text = "web:build ui:sto"
            // The field has a file with the completion provider. Open this file in the editor of the test and complete at the end of the text.
            val document = field.document
            val file = PsiDocumentManager.getInstance(project).getPsiFile(document) ?: error("The field has no file")
            myFixture.openFileInEditor(file.virtualFile)
            myFixture.editor.caretModel.moveToOffset(document.textLength)
            myFixture.complete(CompletionType.BASIC)
            assertEquals("web:build ui:storybook", document.text)
        } finally {
            Disposer.dispose(editor)
        }
    }
}

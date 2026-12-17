package io.github.artptr.moonexplorer.settings

import com.intellij.icons.AllIcons
import com.intellij.openapi.components.service
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.openapi.util.io.FileUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.cli.CliResult
import io.github.artptr.moonexplorer.cli.MoonExecutableSearch
import io.github.artptr.moonexplorer.model.MoonFailure
import io.github.artptr.moonexplorer.model.MoonTasksServiceTestCase
import io.github.artptr.moonexplorer.model.TasksState
import io.github.artptr.moonexplorer.model.awaitState
import io.github.artptr.moonexplorer.testData.fakeMoonExecutable
import java.io.File
import java.nio.file.Path

/** Apply loads the tasks again. Thus the test uses [MoonTasksServiceTestCase], which also resets the settings in tearDown. */
class MoonSettingsConfigurableTest : MoonTasksServiceTestCase() {

    private lateinit var settings: MoonSettings
    private lateinit var configurable: MoonSettingsConfigurable

    override fun setUp() {
        super.setUp()
        settings = project.service<MoonSettings>()
        settings.resetForTests()
        configurable = MoonSettingsConfigurable(project)
    }

    override fun tearDown() {
        try {
            configurable.disposeUIResources()
        } finally {
            super.tearDown()
        }
    }

    private fun awaitFoundText(expected: String) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "Expected <$expected>, but the page shows <${configurable.foundLabel.text}>" },
            { configurable.foundLabel.text == expected },
            10,
        )
    }

    private fun uses(path: Any) = MoonExplorerBundle.message("settings.found.uses", path.toString())

    fun testSettingsPageIsRegistered() {
        val registered = Configurable.PROJECT_CONFIGURABLE.getExtensions(project)
            .any { it.id == MoonSettingsConfigurable.ID && it.parentId == "tools" }
        assertTrue("The settings page must be in Settings | Tools", registered)
    }

    fun testPageShowsThePathThatThePluginFound() {
        val moon = fakeMoonExecutable()
        settings.executablePath = moon.toString()
        configurable.createComponent()
        configurable.reset()
        awaitFoundText(uses(moon))
        assertNull("The page shows no icon for the path that the plugin uses", configurable.foundLabel.icon)
    }

    fun testLongStatusTextDoesNotMakeThePageWider() {
        configurable.createComponent()
        configurable.foundLabel.text = MoonExplorerBundle.message("settings.found.otherExecutable", "/a".repeat(200))
        // The layout uses the minimum width. A large minimum width makes the page wider than the settings dialog.
        assertTrue("The minimum width is ${configurable.foundLabel.minimumSize.width}", configurable.foundLabel.minimumSize.width <= JBUI.scale(200))
        assertTrue("The preferred width is ${configurable.foundLabel.preferredSize.width}", configurable.foundLabel.preferredSize.width <= JBUI.scale(560))
    }

    fun testPageShowsTheSearchTextBeforeTheResult() {
        configurable.createComponent()
        configurable.reset()
        // The search runs on a background thread. Thus reset returns before the result is available.
        assertEquals(MoonExplorerBundle.message("settings.found.searching"), configurable.foundLabel.text)
    }

    fun testPageIsModifiedWhenTheSavedPathChanges() {
        val path = File(FileUtil.getTempDirectory(), "custom-moon").path
        configurable.createComponent()
        configurable.reset()
        settings.executablePath = path
        assertTrue(configurable.isModified)
        configurable.reset()
        assertEquals(path, settings.executablePath)
    }

    fun testPageFindsMoonWithTheTextOfTheFieldBeforeApply() {
        val moon = fakeMoonExecutable()
        configurable.createComponent()
        configurable.reset()
        configurable.updateFoundPath(moon.toString(), delayMillis = 0)
        awaitFoundText(uses(moon))
        assertEquals("The saved path must not change before Apply", "", settings.executablePath)
    }

    private fun pathField(): TextFieldWithBrowseButton =
        UIUtil.findComponentOfType(configurable.createComponent(), TextFieldWithBrowseButton::class.java)
            ?: error("The settings page has no path field")

    fun testApplySavesThePathAndLoadsTheTasksAgain() {
        service.queryProjects = { CliResult.Failed("from apply") }
        val moon = fakeMoonExecutable()
        configurable.createComponent()
        configurable.reset()
        pathField().text = moon.toString()
        assertTrue(configurable.isModified)
        configurable.apply()
        assertEquals(moon.toString(), settings.executablePath)
        service.awaitState(TasksState.MoonFailed(MoonFailure.Error("from apply")))
    }

    fun testApplySendsOneSettingsMessageOnlyAfterAChange() {
        var messages = 0
        project.messageBus.connect(testRootDisposable).subscribe(MoonSettingsListener.TOPIC, MoonSettingsListener { messages++ })
        configurable.createComponent()
        configurable.reset()
        assertFalse(configurable.isModified)
        configurable.apply()
        assertEquals("Apply without a change", 0, messages)
        configurable.timeoutField.text = "120"
        configurable.apply()
        assertEquals("Apply with a change", 1, messages)
    }

    fun testPathThatIsNotValidShowsAnError() {
        configurable.createComponent()
        configurable.reset()
        pathField().text = "bad\u0000path"
        // The page checks the path on input. Thus the user sees the error before Apply.
        val panel = configurable.createComponent() as DialogPanel
        val errors = panel.validationsOnInput.values.flatten().mapNotNull { it.validate() }
        assertEquals(listOf(MoonExplorerBundle.message("settings.executablePath.invalid")), errors.map { it.message })
        pathField().text = "/tools/moon"
        assertEmpty(panel.validationsOnInput.values.flatten().mapNotNull { it.validate() })
    }

    fun testNewSearchReplacesTheResultOfThePreviousSearch() {
        val first = fakeMoonExecutable()
        val second = fakeMoonExecutable()
        configurable.createComponent()
        val slow = configurable.updateFoundPath(first.toString(), delayMillis = 1_000)
        configurable.updateFoundPath(second.toString(), delayMillis = 0)
        awaitFoundText(uses(second))
        PlatformTestUtil.waitWithEventsDispatching("The first search must stop", { slow.isCompleted }, 10)
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        assertEquals(uses(second), configurable.foundLabel.text)
    }

    fun testPageShowsAndSavesTheDebugOption() {
        configurable.createComponent()
        configurable.reset()
        assertTrue(configurable.debugWithoutCacheCheckBox.isSelected)
        configurable.debugWithoutCacheCheckBox.isSelected = false
        assertTrue(configurable.isModified)
        configurable.apply()
        assertFalse(settings.debugWithoutCache)
        settings.debugWithoutCache = true
        configurable.reset()
        assertTrue(configurable.debugWithoutCacheCheckBox.isSelected)
    }

    fun testPageShowsTheSavedTimeout() {
        settings.timeoutSeconds = 300
        configurable.createComponent()
        configurable.reset()
        assertEquals("300", configurable.timeoutField.text)
    }

    fun testTimeoutThatIsNotValidShowsAnError() {
        val panel = configurable.createComponent() as DialogPanel
        configurable.reset()
        val expected = MoonExplorerBundle.message("settings.timeout.invalid", "1", "86400")
        for (text in listOf("0", "abc", "90000")) {
            configurable.timeoutField.text = text
            val errors = panel.validationsOnInput.values.flatten().mapNotNull { it.validate() }
            assertEquals("Text <$text>", listOf(expected), errors.map { it.message })
        }
        configurable.timeoutField.text = "90"
        assertEmpty(panel.validationsOnInput.values.flatten().mapNotNull { it.validate() })
    }

    fun testApplyRejectsATimeoutThatIsNotValid() {
        configurable.createComponent()
        configurable.reset()
        configurable.timeoutField.text = "0"
        assertTrue(configurable.isModified)
        assertThrows(ConfigurationException::class.java) { configurable.apply() }
        assertEquals(MoonSettings.DEFAULT_TIMEOUT_SECONDS, settings.timeoutSeconds)
    }

    fun testApplySavesTheTimeoutWithoutSpacesAndLoadsTheTasksAgain() {
        service.queryProjects = { CliResult.Failed("from timeout") }
        configurable.createComponent()
        configurable.reset()
        configurable.timeoutField.text = " 300 "
        configurable.apply()
        assertEquals(300, settings.timeoutSeconds)
        assertEquals("300", configurable.timeoutField.text)
        assertFalse("The page must not be modified after apply", configurable.isModified)
        service.awaitState(TasksState.MoonFailed(MoonFailure.Error("from timeout")))
    }

    fun testPathThatIsNotAnExecutableShowsAWarningWithTheExecutableThatThePluginUses() {
        val moon = Path.of("/work/node_modules/.bin/moon")
        val notExecutable = Path.of("/work/README.md")
        val check = MoonExecutableCheck(notExecutable, MoonExecutableSearch(moon, listOf(notExecutable)))
        val status = MoonSettingsConfigurable.FoundStatus.of(notExecutable.toString(), check)
        assertEquals(MoonExplorerBundle.message("settings.found.otherExecutable", moon.toString()), status.text)
        assertEquals(MoonSettingsConfigurable.Level.WARNING, status.level)
    }

    fun testPageShowsTheWarningAfterTheSearch() {
        val missing = File(FileUtil.getTempDirectory(), "missing-moon").path
        configurable.createComponent()
        configurable.reset()
        configurable.updateFoundPath(missing, delayMillis = 0)
        // The search continues after the missing file. The result depends on this computer: a warning with a moon executable, or an error.
        PlatformTestUtil.waitWithEventsDispatching(
            { "The page must show a warning or an error, but it shows <${configurable.foundLabel.text}>" },
            { configurable.foundLabel.icon != null },
            10,
        )
        val expected = setOf(MoonSettingsConfigurable.Level.WARNING.icon, MoonSettingsConfigurable.Level.ERROR.icon)
        assertTrue(configurable.foundLabel.icon in expected)
    }

    fun testStatusForTheConfiguredPathAndForAnEmptyField() {
        val moon = Path.of("/tools/moon")
        val used = MoonSettingsConfigurable.FoundStatus.of("/tools/moon", MoonExecutableCheck(moon, MoonExecutableSearch(moon, listOf(moon))))
        assertEquals(MoonSettingsConfigurable.FoundStatus(uses(moon), MoonSettingsConfigurable.Level.INFO), used)
        val automatic = MoonSettingsConfigurable.FoundStatus.of(" ", MoonExecutableCheck(null, MoonExecutableSearch(moon, emptyList())))
        assertEquals(MoonSettingsConfigurable.FoundStatus(uses(moon), MoonSettingsConfigurable.Level.INFO), automatic)
    }

    fun testStatusWhenThePluginCannotFindMoonIsAnError() {
        val none = MoonExecutableSearch(null, emptyList())
        val empty = MoonSettingsConfigurable.FoundStatus.of("", MoonExecutableCheck(null, none))
        assertEquals(MoonSettingsConfigurable.FoundStatus(MoonExplorerBundle.message("settings.found.notFound"), MoonSettingsConfigurable.Level.ERROR), empty)
        val configured = Path.of("/tools/moon")
        val withPath = MoonSettingsConfigurable.FoundStatus.of("/tools/moon", MoonExecutableCheck(configured, none))
        assertEquals(
            MoonSettingsConfigurable.FoundStatus(MoonExplorerBundle.message("settings.found.pathNotFound"), MoonSettingsConfigurable.Level.ERROR),
            withPath,
        )
        assertEquals(AllIcons.General.Error, MoonSettingsConfigurable.Level.ERROR.icon)
    }

    fun testRelativePathWithoutWorkspaceRootIsAWarningIfThePluginFindsMoon() {
        // The light test project is not a moon workspace. Then the plugin cannot resolve a relative path, and the configured path is null.
        val moon = Path.of("/tools/moon")
        val status = MoonSettingsConfigurable.FoundStatus.of("bin/moon", MoonExecutableCheck(null, MoonExecutableSearch(moon, emptyList())))
        assertEquals(MoonSettingsConfigurable.Level.WARNING, status.level)
        // The plugin did not examine a file. Thus the text does not tell that the file is not an executable.
        assertEquals(MoonExplorerBundle.message("settings.found.unusablePath", moon.toString()), status.text)
    }

    fun testPathThatThePluginCannotResolveIsAnErrorIfThePluginCannotFindMoon() {
        val status = MoonSettingsConfigurable.FoundStatus.of("bad\u0000path", MoonExecutableCheck(null, MoonExecutableSearch(null, emptyList())))
        assertEquals(MoonSettingsConfigurable.Level.ERROR, status.level)
        assertEquals(MoonExplorerBundle.message("settings.found.unusablePathNotFound"), status.text)
    }

    fun testApplyRejectsAPathThatIsNotValid() {
        configurable.createComponent()
        configurable.reset()
        pathField().text = "bad\u0000path"
        assertTrue(configurable.isModified)
        assertThrows(ConfigurationException::class.java) { configurable.apply() }
        assertEquals("", settings.executablePath)
    }

    fun testDebugCommentTellsAboutThePluginsOnlyIfOneIsNotLoaded() {
        assertEquals(MoonExplorerBundle.message("settings.debugWithoutCache.comment"), MoonSettingsConfigurable.debugComment { true })
        assertEquals(MoonExplorerBundle.message("settings.debugWithoutCache.commentNoDebug"), MoonSettingsConfigurable.debugComment { it != "JavaScriptDebugger" })
    }

    fun testTimeoutHelpTellsThatTheTimeoutIsNotForTheTasksThatYouRun() {
        val help = MoonExplorerBundle.message("settings.timeout.help", MoonSettings.DEFAULT_TIMEOUT_SECONDS.toString())
        assertTrue(help.contains(MoonSettings.DEFAULT_TIMEOUT_SECONDS.toString()))
        assertTrue(help.contains("does not apply to the tasks that you run"))
    }
}

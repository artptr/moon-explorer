package io.github.artptr.moonexplorer.settings

import com.intellij.openapi.util.JDOMUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.xmlb.XmlSerializer

class MoonSettingsTest : BasePlatformTestCase() {

    /** Reads [xml] in the format of the workspace file. Then it gives the settings with the loaded state. */
    private fun load(xml: String): MoonSettings {
        val state = XmlSerializer.deserialize(JDOMUtil.load(xml), MoonSettings.SettingsState::class.java)
        return MoonSettings().apply { loadState(state) }
    }

    private fun oldGrouping(value: String) = load("""<component name="MoonExplorerSettings"><option name="taskGrouping" value="$value" /></component>""")

    fun testOldStackValueBecomesStackAndProject() {
        val settings = oldGrouping("STACK")
        assertEquals(TaskCategory.STACK, settings.taskCategory)
        assertEquals(TaskGrouping.PROJECT, settings.mainGroup)
        assertNull(settings.state.taskGrouping)
    }

    fun testOldTaskNameValueBecomesNoneAndTaskName() {
        val settings = oldGrouping("TASK_NAME")
        assertEquals(TaskCategory.NONE, settings.taskCategory)
        assertEquals(TaskGrouping.TASK_NAME, settings.mainGroup)
        assertNull(settings.state.taskGrouping)
    }

    fun testDefaultValuesAreNoneAndProject() {
        val settings = load("""<component name="MoonExplorerSettings" />""")
        assertEquals(TaskCategory.NONE, settings.taskCategory)
        assertEquals(TaskGrouping.PROJECT, settings.mainGroup)
    }

    fun testNewValuesAreKeptAfterSaveAndLoad() {
        val settings = MoonSettings()
        settings.taskCategory = TaskCategory.LAYER
        settings.mainGroup = TaskGrouping.TASK_NAME
        val xml = JDOMUtil.write(XmlSerializer.serialize(settings.state))
        assertFalse(xml.contains("\"taskGrouping\""))

        val loaded = load(xml)
        assertEquals(TaskCategory.LAYER, loaded.taskCategory)
        assertEquals(TaskGrouping.TASK_NAME, loaded.mainGroup)
    }

    // ADR 0009: the Debug action adds --force by default.
    fun testDebugWithoutCacheIsOnByDefaultAndKeptAfterSaveAndLoad() {
        assertTrue(load("""<component name="MoonExplorerSettings" />""").debugWithoutCache)
        val settings = MoonSettings()
        settings.debugWithoutCache = false
        assertFalse(load(JDOMUtil.write(XmlSerializer.serialize(settings.state))).debugWithoutCache)
    }

    fun testBlankPathIsSavedAsEmpty() {
        val settings = MoonSettings()
        settings.executablePath = "   "
        assertEquals("", settings.executablePath)
        assertNull(settings.state.executablePath)
    }

    // Issue #26 sets the time limit to 60 seconds. If you change the default value, also change this test.
    fun testDefaultTimeoutIsOneMinute() {
        assertEquals(60, MoonSettings.SettingsState().timeoutSeconds)
        assertEquals(60, MoonSettings().timeoutSeconds)
    }

    fun testTimeoutOutsideTheRangeIsNotUsed() {
        val settings = MoonSettings()
        for (value in listOf(0, -5, MoonSettings.MAX_TIMEOUT_SECONDS + 1)) {
            assertThrows(IllegalArgumentException::class.java) { settings.timeoutSeconds = value }
            assertEquals(MoonSettings.DEFAULT_TIMEOUT_SECONDS, settings.state.timeoutSeconds)
            // A stored value outside the range, for example from a changed workspace file, gives the default value.
            settings.state.timeoutSeconds = value
            assertEquals("Stored value $value", MoonSettings.DEFAULT_TIMEOUT_SECONDS, settings.timeoutSeconds)
            settings.state.timeoutSeconds = MoonSettings.DEFAULT_TIMEOUT_SECONDS
        }
    }

    fun testParseTimeoutAcceptsOnlyWholeNumbersInTheRange() {
        assertEquals(1, MoonSettings.parseTimeoutSeconds("1"))
        assertEquals(120, MoonSettings.parseTimeoutSeconds(" 120 "))
        assertEquals(86_400, MoonSettings.parseTimeoutSeconds("86400"))
        for (text in listOf("", " ", "0", "-1", "1.5", "abc", "86401", "99999999999")) {
            assertNull("Text <$text>", MoonSettings.parseTimeoutSeconds(text))
        }
    }

    fun testPinKeepsThePinSequenceAndEachTargetOnce() {
        val settings = MoonSettings()
        settings.pin(listOf("web:build", "api:audit"))
        settings.pin(listOf("api:audit", "db:lint", "db:lint"))
        assertEquals(listOf("web:build", "api:audit", "db:lint"), settings.pinnedTargets)
        assertTrue(settings.isPinned("api:audit"))
        assertFalse(settings.isPinned("ui:build"))
    }

    fun testPinnedTargetsRemoveTheDuplicatesOfAChangedWorkspaceFile() {
        val settings = load(
            """<component name="MoonExplorerSettings"><option name="pinnedTargets"><list>""" +
                """<option value="web:build" /><option value="api:audit" /><option value="web:build" /></list></option></component>""",
        )
        assertEquals(listOf("web:build", "api:audit"), settings.pinnedTargets)
        settings.unpin(listOf("web:build"))
        assertEquals("Unpin removes all copies", listOf("api:audit"), settings.pinnedTargets)
    }

    fun testPinnedTargetsAreACopy() {
        val settings = MoonSettings()
        settings.pin(listOf("web:build"))
        assertNotSame(settings.state.pinnedTargets, settings.pinnedTargets)
    }

    fun testUnpinRemovesOnlyTheTargets() {
        val settings = MoonSettings()
        settings.pin(listOf("web:build", "api:audit", "db:lint"))
        settings.unpin(listOf("api:audit", "ui:build"))
        assertEquals(listOf("web:build", "db:lint"), settings.pinnedTargets)
    }

    fun testPinChangesTheModificationCount() {
        val settings = MoonSettings()
        val before = settings.stateModificationCount
        settings.pin(listOf("web:build"))
        val afterPin = settings.stateModificationCount
        assertTrue(afterPin > before)
        settings.pin(listOf("web:build"))
        assertEquals(afterPin, settings.stateModificationCount)
        settings.unpin(listOf("web:build"))
        assertTrue(settings.stateModificationCount > afterPin)
    }

    fun testPinnedTargetsAreKeptAfterSaveAndLoad() {
        val settings = MoonSettings()
        settings.pin(listOf("web:build", "api:audit"))
        val loaded = load(JDOMUtil.write(XmlSerializer.serialize(settings.state)))
        assertEquals(listOf("web:build", "api:audit"), loaded.pinnedTargets)
    }
}

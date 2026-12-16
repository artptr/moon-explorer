package io.github.artptr.moonexplorer.model

import io.github.artptr.moonexplorer.cli.CliResult
import io.github.artptr.moonexplorer.settings.MoonSettingsListener

class MoonSettingsChangeListenerTest : MoonTasksServiceTestCase() {

    fun testSettingsMessageLoadsTheTasksAgain() {
        service.queryProjects = { CliResult.Failed("from the settings message") }
        // plugin.xml registers the listener. Thus the message gets to the listener without a subscription in the test.
        project.messageBus.syncPublisher(MoonSettingsListener.TOPIC).settingsChanged()
        service.awaitState(TasksState.MoonFailed(MoonFailure.Error("from the settings message")))
    }
}

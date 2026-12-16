package io.github.artptr.moonexplorer.settings

import com.intellij.util.messages.Topic

/**
 * Gets a message after the settings page saves a change.
 * The package `settings` does not use the packages `model`, `run`, or `ui`. Thus the settings page does not load the tasks again itself.
 * `model.MoonSettingsChangeListener` gets the message and loads the tasks again. Refer to ADR 0007.
 */
fun interface MoonSettingsListener {

    /** The settings changed, for example the path to the `moon` executable or the time limit. */
    fun settingsChanged()

    companion object {
        @JvmField
        @Topic.ProjectLevel
        val TOPIC: Topic<MoonSettingsListener> = Topic(MoonSettingsListener::class.java, Topic.BroadcastDirection.NONE)
    }
}

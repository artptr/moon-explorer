package io.github.artptr.moonexplorer.run

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.project.Project

/**
 * Makes the moon run configurations. An optional module gives a provider for a subclass of [MoonRunConfiguration].
 * For example, the subclass of the JavaScript module gives the Debug action. Refer to docs/adr/0009-javascript-plugin-optional-dependency.md.
 * [MoonConfigurationFactory] uses the first provider. If there is no provider, the factory makes a [MoonRunConfiguration].
 */
interface MoonRunConfigurationProvider {

    /** Makes a run configuration with [name] for [project] and [factory]. */
    fun create(project: Project, factory: ConfigurationFactory, name: String): MoonRunConfiguration

    companion object {
        val EP_NAME: ExtensionPointName<MoonRunConfigurationProvider> =
            ExtensionPointName.create("io.github.artptr.moonexplorer.runConfigurationProvider")

        /** Gives the provider that makes the moon run configurations: the first extension, or null. */
        fun first(): MoonRunConfigurationProvider? = EP_NAME.extensionList.firstOrNull()
    }
}

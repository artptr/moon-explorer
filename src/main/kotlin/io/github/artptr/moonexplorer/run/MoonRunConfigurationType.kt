package io.github.artptr.moonexplorer.run

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.openapi.components.BaseState
import com.intellij.openapi.project.Project
import io.github.artptr.moonexplorer.MoonExplorerBundle
import io.github.artptr.moonexplorer.MoonIcons

/**
 * The run configuration type "moon". A configuration runs `moon run <targets> [--affected] [--force] [-- <arguments>]`.
 * A configuration can also set the environment variables of the moon process.
 */
class MoonRunConfigurationType : ConfigurationTypeBase(
    ID,
    MoonExplorerBundle.message("run.configuration.type.name"),
    MoonExplorerBundle.message("run.configuration.type.description"),
    MoonIcons.Moon,
) {
    /** The factory of the type. The type has only this factory. */
    val factory: ConfigurationFactory = MoonConfigurationFactory(this)

    init {
        addFactory(factory)
    }

    companion object {
        const val ID = "MoonRunConfiguration"

        /** Gives the registered type. Fails if `plugin.xml` does not register the type. */
        fun getInstance(): MoonRunConfigurationType = ConfigurationTypeUtil.findConfigurationType(MoonRunConfigurationType::class.java)
    }
}

/** Makes moon run configurations. */
class MoonConfigurationFactory(type: MoonRunConfigurationType) : ConfigurationFactory(type) {

    // The ID is in the saved configurations. Do not change it.
    override fun getId(): String = "moon"

    /**
     * Makes the template of the moon run configurations. The IDE makes each configuration from the template. Thus all configurations have the class of the template.
     * If an optional module gives a [MoonRunConfigurationProvider], the provider makes the template.
     */
    override fun createTemplateConfiguration(project: Project): RunConfiguration {
        val name = MoonExplorerBundle.message("run.configuration.type.name")
        return MoonRunConfigurationProvider.EP_NAME.extensionList.firstOrNull()?.create(project, this, name)
            ?: MoonRunConfiguration(project, this, name)
    }

    override fun getOptionsClass(): Class<out BaseState> = MoonRunConfigurationOptions::class.java
}

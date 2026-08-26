package io.springinitio.initializr

import com.intellij.ide.util.projectWizard.ModuleBuilder
import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.openapi.module.ModuleType
import com.intellij.openapi.module.ModuleTypeManager
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.openapi.roots.ui.configuration.ModulesProvider
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.IconLoader
import io.springinitio.initializr.client.InitializrClient
import io.springinitio.initializr.client.InitializrMetadata
import io.springinitio.initializr.ui.DependenciesStep
import io.springinitio.initializr.ui.SettingsStep
import io.springinitio.initializr.ui.WizardState

class SpringInitializrModuleBuilder : ModuleBuilder() {

    private val state = WizardState()
    private var loadedMetadata: InitializrMetadata? = null

    override fun getModuleType(): ModuleType<*> =
        ModuleTypeManager.getInstance().findByID("JAVA_MODULE")

    override fun getPresentableName(): String = "Spring Initializr Wizard"

    override fun getDescription(): String =
        "Generate a Spring Boot project using a Spring Initializr server."

    override fun getNodeIcon() = IconLoader.getIcon("/icons/springIcon.svg", javaClass)

    override fun getCustomOptionsStep(
        context: WizardContext,
        parentDisposable: Disposable
    ): ModuleWizardStep {
        if (loadedMetadata == null) {
            val result = arrayOfNulls<InitializrMetadata?>(1)
            val ok = ProgressManager.getInstance().runProcessWithProgressSynchronously(
                {
                    try {
                        result[0] = InitializrClient().fetchMetadata()
                    } catch (e: Exception) {
                        result[0] = null
                    }
                },
                "Contacting Spring Initializr server…",
                true,
                null
            )
            loadedMetadata = result[0]
            if (!ok || loadedMetadata == null) {
                Messages.showErrorDialog(
                    "Could not load metadata from the Spring Initializr server. " +
                        "Check your network connection; Finish is disabled until reachable.",
                    "Spring Initializr"
                )
            }
        }
        return SettingsStep(state, loadedMetadata)
    }

    override fun createWizardSteps(
        context: WizardContext,
        modulesProvider: ModulesProvider
    ): Array<ModuleWizardStep> =
        arrayOf(DependenciesStep(state))

    override fun setupRootModel(model: ModifiableRootModel) {
        // Placeholder until plan 004 wires real generation.
        doAddContentEntry(model)
    }
}

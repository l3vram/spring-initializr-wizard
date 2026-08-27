package io.springinitio.initializr

import com.intellij.ide.util.projectWizard.ModuleBuilder
import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.openapi.module.ModuleType
import com.intellij.openapi.module.ModuleTypeManager
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.module.ModifiableModuleModel
import com.intellij.openapi.roots.ContentEntry
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.openapi.roots.ui.configuration.ModulesProvider
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.vfs.VfsUtil
import io.springinitio.initializr.client.InitializrClient
import io.springinitio.initializr.client.InitializrException
import io.springinitio.initializr.client.InitializrMetadata
import io.springinitio.initializr.gen.ProjectGenerator
import io.springinitio.initializr.settings.InitializrSettings
import io.springinitio.initializr.ui.DependenciesStep
import io.springinitio.initializr.ui.SettingsStep
import io.springinitio.initializr.ui.WizardState
import java.nio.file.Paths

class SpringInitializrModuleBuilder : ModuleBuilder() {

    private val state = WizardState()
    private var loadedMetadata: InitializrMetadata? = null
    private var targetDir: java.io.File? = null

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
        val savedUrl = InitializrSettings.getInstance().serverUrl
        if (loadedMetadata == null) {
            val result = arrayOfNulls<InitializrMetadata?>(1)
            val ok = ProgressManager.getInstance().runProcessWithProgressSynchronously(
                {
                    try {
                        result[0] = InitializrClient(savedUrl).fetchMetadata()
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
                    "Could not load metadata from $savedUrl. Check your network connection or press Reload in the wizard after correcting the URL.",
                    "Spring Initializr"
                )
            }
        }
        return SettingsStep(state, loadedMetadata, savedUrl)
    }

    override fun createWizardSteps(
        context: WizardContext,
        modulesProvider: ModulesProvider
    ): Array<ModuleWizardStep> =
        arrayOf(DependenciesStep(state))

    override fun setupRootModel(model: ModifiableRootModel) {
        val contentEntry = doAddContentEntry(model)
        contentEntry?.file?.let { targetDir = java.io.File(it.path) }
    }

    override fun commitModule(project: Project, model: ModifiableModuleModel?): com.intellij.openapi.module.Module? {
        val dir = targetDir ?: return super.commitModule(project, model)
        val request = state.toGenerationRequest()
        val client = InitializrClient(state.serverUrl.ifBlank { "https://start.spring.io" })
        var failure: String? = null
        val ok = ProgressManager.getInstance().runProcessWithProgressSynchronously(
            {
                val indicator = ProgressManager.getInstance().progressIndicator
                try {
                    val result = ProjectGenerator(client).generate(request, dir.toPath(), indicator)
                    if (result.skippedEntries.isNotEmpty()) {
                        com.intellij.openapi.diagnostic.Logger.getInstance(
                            SpringInitializrModuleBuilder::class.java
                        ).warn("Skipped ${result.skippedEntries.size} archive entries escaping target: ${result.skippedEntries}")
                    }
                    VfsUtil.markDirtyAndRefresh(true, true, true, dir)
                } catch (e: InitializrException) {
                    failure = e.message ?: "Unknown error during project generation"
                }
            },
            "Generating Spring Boot project",
            true,
            project
        )
        if (failure != null) {
            Messages.showErrorDialog(project, failure, "Project Generation Failed")
            throw RuntimeException(failure)
        }
        if (!ok) {
            throw RuntimeException("Project generation was cancelled")
        }
        return super.commitModule(project, model)
    }
}

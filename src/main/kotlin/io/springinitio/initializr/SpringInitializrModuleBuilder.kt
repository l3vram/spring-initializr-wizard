package io.springinitio.initializr

import com.intellij.ide.util.projectWizard.ModuleBuilder
import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.openapi.module.ModuleType
import com.intellij.openapi.module.ModuleTypeManager
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.module.ModifiableModuleModel
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.openapi.roots.ui.configuration.ModulesProvider
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.Disposable
import com.intellij.openapi.diagnostic.Logger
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

class SpringInitializrModuleBuilder : ModuleBuilder() {

    private val state = WizardState()
    private var loadedMetadata: InitializrMetadata? = null
    private var wizardContext: WizardContext? = null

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
        wizardContext = context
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
        return SettingsStep(state, loadedMetadata, savedUrl) { name ->
            if (name.isNotBlank()) context.projectName = name
        }
    }

    override fun createWizardSteps(
        context: WizardContext,
        modulesProvider: ModulesProvider
    ): Array<ModuleWizardStep> =
        arrayOf(DependenciesStep(state))

    override fun setupRootModel(model: ModifiableRootModel) {
        doAddContentEntry(model)
    }

    override fun commitModule(project: Project, model: ModifiableModuleModel?): com.intellij.openapi.module.Module? {
        val path = contentEntryPath?.takeIf { it.isNotBlank() }
        if (path == null) {
            Messages.showErrorDialog(
                project,
                "Could not determine the project directory; nothing was generated.",
                "Spring Initializr"
            )
            return super.commitModule(project, model)
        }

        val dir = java.io.File(path)
        val request = state.toGenerationRequest()
        val client = InitializrClient(state.serverUrl.ifBlank { InitializrSettings.DEFAULT_SERVER_URL })

        var failure: String? = null
        var skipped: List<String> = emptyList()

        val completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(
            {
                val indicator = ProgressManager.getInstance().progressIndicator
                try {
                    if (!dir.exists() && !dir.mkdirs()) {
                        failure = "Could not create the project directory: $path"
                        return@runProcessWithProgressSynchronously
                    }
                    val result = ProjectGenerator(client).generate(request, dir.toPath(), indicator)
                    skipped = result.skippedEntries
                } catch (e: InitializrException) {
                    failure = e.message ?: "Unknown error during project generation"
                } catch (e: java.io.IOException) {
                    failure = e.message ?: "Could not write the generated project to disk"
                }
            },
            "Generating Spring Boot Project…",
            true,
            project
        )

        if (!completed) throw RuntimeException("Project generation was cancelled")
        if (failure != null) {
            Messages.showErrorDialog(project, failure, "Project Generation Failed")
            throw RuntimeException(failure)
        }

        if (skipped.isNotEmpty()) {
            Logger.getInstance(SpringInitializrModuleBuilder::class.java)
                .warn("Skipped ${skipped.size} archive entries escaping target: $skipped")
        }

        // Synchronous refresh so the platform sees the files before the module is created.
        VfsUtil.markDirtyAndRefresh(false, true, true, dir)

        return super.commitModule(project, model)
    }
}

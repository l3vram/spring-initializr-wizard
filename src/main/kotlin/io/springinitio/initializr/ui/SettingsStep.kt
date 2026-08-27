package io.springinitio.initializr.ui

import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.progress.ProgressManager
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import io.springinitio.initializr.client.InitializrClient
import io.springinitio.initializr.client.InitializrException
import io.springinitio.initializr.client.InitializrMetadata
import io.springinitio.initializr.settings.InitializrSettings
import java.awt.BorderLayout
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JPanel

class SettingsStep(
    private val state: WizardState,
    metadata: InitializrMetadata?,
    initialServerUrl: String = InitializrSettings.DEFAULT_SERVER_URL,
    private val onProjectNameChanged: (String) -> Unit = {}
) : ModuleWizardStep() {

    private var metadata: InitializrMetadata? = metadata

    private val serverUrlField = JBTextField(initialServerUrl)
    private val reloadButton = JButton("Reload")
    private val typeCombo = JComboBox<String>(arrayOf("maven-project", "gradle-project", "gradle-kotlin-dsl"))
    private val languageCombo = JComboBox<String>()
    private val bootVersionCombo = JComboBox<String>()
    private val javaVersionCombo = JComboBox<String>()
    private val packagingCombo = JComboBox<String>()
    private val groupIdField = JBTextField()
    private val artifactIdField = JBTextField()
    private val versionField = JBTextField()
    private val nameField = JBTextField()
    private val descriptionField = JBTextField()
    private val packageNameField = JBTextField()
    private val statusLabel = JBLabel().apply {
        foreground = JBColor.RED
        border = JBUI.Borders.emptyTop(10)
    }

    private var nameEditedManually = false
    private var packageNameEditedManually = false
    private var syncing = false
    private var verifiedServerUrl: String = initialServerUrl.trim().removeSuffix("/")

    private val mainPanel: JPanel = JPanel(BorderLayout()).apply {
        border = JBUI.Borders.empty(12, 16)
        val serverUrlPanel = JPanel(BorderLayout()).apply {
            add(serverUrlField, BorderLayout.CENTER)
            val reloadWrapper = JPanel(BorderLayout()).apply {
                border = JBUI.Borders.emptyLeft(8)
                add(reloadButton, BorderLayout.CENTER)
            }
            add(reloadWrapper, BorderLayout.EAST)
        }
        val builder = FormBuilder.createFormBuilder()
            .addLabeledComponent("Server base URL:", serverUrlPanel)
            .addLabeledComponent("Project type:", typeCombo)
            .addLabeledComponent("Language:", languageCombo)
            .addLabeledComponent("Spring Boot version:", bootVersionCombo)
            .addLabeledComponent("Java version:", javaVersionCombo)
            .addLabeledComponent("Packaging:", packagingCombo)
            .addLabeledComponent("Group ID:", groupIdField)
            .addLabeledComponent("Artifact ID:", artifactIdField)
            .addLabeledComponent("Version:", versionField)
            .addLabeledComponent("Name:", nameField)
            .addLabeledComponent("Description:", descriptionField)
            .addLabeledComponent("Package name:", packageNameField)
            .addComponent(statusLabel)
        builder.panel.let { add(it, BorderLayout.NORTH) }
    }

    init {
        populateCombos()
        applyMetadataDefaults()
        wireSync()
        wireReload()
        updateComboEnablement()
        if (metadata == null) {
            statusLabel.text = "<html>Metadata unavailable; check the server URL and press Reload</html>"
            verifiedServerUrl = ""
        }
    }

    private fun updateComboEnablement() {
        val enabled = metadata != null
        languageCombo.isEnabled = enabled
        bootVersionCombo.isEnabled = enabled
        javaVersionCombo.isEnabled = enabled
        packagingCombo.isEnabled = enabled
    }

    private fun populateCombos() {
        val md = metadata ?: return
        md.language?.values?.map { it.id }?.forEach { languageCombo.addItem(it) }
        md.bootVersion?.values?.map { it.id }?.forEach { bootVersionCombo.addItem(it) }
        md.javaVersion?.values?.map { it.id }?.forEach { javaVersionCombo.addItem(it) }
        md.packaging?.values?.map { it.id }?.forEach { packagingCombo.addItem(it) }
    }

    private fun applyMetadataDefaults() {
        val md = metadata ?: return
        md.language?.default?.let { languageCombo.selectedItem = it }
        md.bootVersion?.default?.let { bootVersionCombo.selectedItem = it }
        md.javaVersion?.default?.let { javaVersionCombo.selectedItem = it }
        md.packaging?.default?.let { packagingCombo.selectedItem = it }
        md.groupId?.default?.let { setProgrammatically(groupIdField, it) }
        md.artifactId?.default?.let { setProgrammatically(artifactIdField, it) }
        md.version?.default?.let { setProgrammatically(versionField, it) }
        md.name?.default?.let { setProgrammatically(nameField, it) }
        md.description?.default?.let { setProgrammatically(descriptionField, it) }
        md.packageName?.default?.let { setProgrammatically(packageNameField, it) }

        if (md.name?.default == null) setProgrammatically(nameField, artifactIdField.text)
        if (md.packageName?.default == null) {
            val g = groupIdField.text.trim()
            val a = artifactIdField.text.trim()
            setProgrammatically(
                packageNameField,
                ProjectFields.sanitizePackageName(if (g.isNotEmpty()) "$g.$a" else a)
            )
        }
    }

    private fun setProgrammatically(field: JBTextField, value: String) {
        syncing = true
        try {
            field.text = value
        } finally {
            syncing = false
        }
    }

    private fun wireSync() {
        artifactIdField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) = recomputeDerivedFields()
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) = recomputeDerivedFields()
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) = recomputeDerivedFields()
        })
        groupIdField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) = recomputeDerivedFields()
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) = recomputeDerivedFields()
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) = recomputeDerivedFields()
        })
        nameField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) { if (!syncing) nameEditedManually = true }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) { if (!syncing) nameEditedManually = true }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) { if (!syncing) nameEditedManually = true }
        })
        packageNameField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) { if (!syncing) packageNameEditedManually = true }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) { if (!syncing) packageNameEditedManually = true }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) { if (!syncing) packageNameEditedManually = true }
        })
    }

    private fun recomputeDerivedFields() {
        if (syncing) return
        val artifactId = artifactIdField.text
        val group = groupIdField.text.trim()
        if (!nameEditedManually) setProgrammatically(nameField, artifactId)
        if (!packageNameEditedManually) {
            setProgrammatically(
                packageNameField,
                ProjectFields.sanitizePackageName(if (group.isNotEmpty()) "$group.$artifactId" else artifactId)
            )
        }
    }

    private fun wireReload() {
        reloadButton.addActionListener {
            val rawUrl = serverUrlField.text.trim()
            if (rawUrl.isBlank()) {
                statusLabel.text = "<html>Server URL must not be blank</html>"
                return@addActionListener
            }
            val url = rawUrl.removeSuffix("/")
            val result = arrayOfNulls<InitializrMetadata?>(1)
            var failureMessage: String? = null
            ProgressManager.getInstance().runProcessWithProgressSynchronously(
                {
                    try {
                        result[0] = InitializrClient(url).fetchMetadata()
                    } catch (e: InitializrException) {
                        failureMessage = e.message ?: "Unknown error"
                    } catch (e: Exception) {
                        failureMessage = e.message ?: "Unknown error"
                    }
                },
                "Contacting Spring Initializr server…",
                true,
                null
            )
            val fetched = result[0]
            if (fetched != null) {
                metadata = fetched
                languageCombo.removeAllItems()
                bootVersionCombo.removeAllItems()
                javaVersionCombo.removeAllItems()
                packagingCombo.removeAllItems()
                populateCombos()
                applyMetadataDefaults()
                updateComboEnablement()
                statusLabel.text = ""
                verifiedServerUrl = url
                InitializrSettings.getInstance().serverUrl = url
            } else {
                val message = "Could not reach $url: ${failureMessage ?: "unknown error"}"
                statusLabel.text = "<html>" +
                    com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(message) +
                    "</html>"
            }
        }
    }

    override fun getComponent(): JComponent = mainPanel

    override fun getPreferredFocusedComponent(): JComponent = artifactIdField

    override fun updateDataModel() {
        state.type = typeCombo.selectedItem?.toString() ?: state.type
        state.language = languageCombo.selectedItem?.toString() ?: state.language
        state.bootVersion = bootVersionCombo.selectedItem?.toString() ?: state.bootVersion
        state.javaVersion = javaVersionCombo.selectedItem?.toString() ?: state.javaVersion
        state.packaging = packagingCombo.selectedItem?.toString() ?: state.packaging
        state.groupId = groupIdField.text.trim()
        state.artifactId = artifactIdField.text.trim()
        state.version = versionField.text.trim()
        state.name = nameField.text.trim()
        state.description = descriptionField.text.trim()
        state.packageName = packageNameField.text.trim()
        state.serverUrl = serverUrlField.text.trim().removeSuffix("/")
        state.metadata = metadata
        state.groups = metadata?.dependencies?.values ?: emptyList()
        if (verifiedServerUrl.isNotEmpty() && state.serverUrl == verifiedServerUrl) {
            InitializrSettings.getInstance().serverUrl = verifiedServerUrl
        }
        onProjectNameChanged(state.artifactId)
    }

    override fun validate(): Boolean {
        val errors = mutableListOf<String>()
        val typedUrl = serverUrlField.text.trim().removeSuffix("/")
        if (typedUrl != verifiedServerUrl) {
            errors += "Server URL changed but not loaded - press Reload to apply it"
        }
        val groupId = groupIdField.text.trim()
        val artifactId = artifactIdField.text.trim()
        val name = nameField.text.trim()
        val packageName = packageNameField.text.trim()
        val description = descriptionField.text.trim()
        val version = versionField.text.trim()
        val bootVersion = bootVersionCombo.selectedItem?.toString()?.trim()

        if (!ProjectFields.isValidGroupId(groupId)) errors += "Group ID must match ${ProjectFields.ID_PATTERN_TEXT}"
        if (!ProjectFields.isValidArtifactId(artifactId)) errors += "Artifact ID must match ${ProjectFields.ID_PATTERN_TEXT}"
        if (!ProjectFields.isValidName(name)) errors += "Name must not be blank"
        if (!ProjectFields.isValidPackageName(packageName)) {
            errors += "Package name must be a valid Java package (letters, digits, _ separated by dots)"
        }
        if (!ProjectFields.isValidDescription(description)) errors += "Description must not be blank"
        if (version.isBlank()) errors += "Version must not be blank"
        if (bootVersion.isNullOrBlank()) errors += "Select a Spring Boot version"
        if (metadata == null) errors += "Metadata unavailable; check the server URL and press Reload"

        if (errors.isNotEmpty()) {
            val message = errors.joinToString("\n")
            statusLabel.text = errors.joinToString(
                separator = "<br>", prefix = "<html>", postfix = "</html>"
            ) { com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(it) }
            throw ConfigurationException(message)
        }
        statusLabel.text = ""
        return true
    }
}

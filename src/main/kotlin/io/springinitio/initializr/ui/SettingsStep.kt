package io.springinitio.initializr.ui

import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.openapi.ui.MessageType
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import io.springinitio.initializr.client.InitializrMetadata
import java.awt.BorderLayout
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JPanel

class SettingsStep(
    private val state: WizardState,
    private val metadata: InitializrMetadata?
) : ModuleWizardStep() {

    private val serverUrlField = JBTextField("https://start.spring.io")
    private val typeCombo = JComboBox<String>(arrayOf("maven-project", "gradle-project", "gradle-kotlin-dsl"))
    private val languageCombo = JComboBox<String>()
    private val bootVersionCombo = JComboBox<String>()
    private val javaVersionCombo = JComboBox<String>()
    private val packagingCombo = JComboBox<String>()
    private val groupIdField = JBTextField()
    private val artifactIdField = JBTextField()
    private val nameField = JBTextField()
    private val descriptionField = JBTextField()
    private val packageNameField = JBTextField()
    private val statusLabel = JBLabel().apply { foreground = java.awt.Color.RED }

    private var nameEditedManually = false
    private var packageNameEditedManually = false

    private val mainPanel: JPanel = JPanel(BorderLayout()).apply {
        val builder = FormBuilder.createFormBuilder()
            .addLabeledComponent("Server base URL:", serverUrlField)
        if (metadata == null) {
            builder.addComponent(JBLabel("Failed to load metadata from server. Finish is disabled until the server is reachable."))
        } else {
            builder
                .addLabeledComponent("Project type:", typeCombo)
                .addLabeledComponent("Language:", languageCombo)
                .addLabeledComponent("Spring Boot version:", bootVersionCombo)
                .addLabeledComponent("Java version:", javaVersionCombo)
                .addLabeledComponent("Packaging:", packagingCombo)
        }
        builder
            .addLabeledComponent("Group ID:", groupIdField)
            .addLabeledComponent("Artifact ID:", artifactIdField)
            .addLabeledComponent("Name:", nameField)
            .addLabeledComponent("Description:", descriptionField)
            .addLabeledComponent("Package name:", packageNameField)
            .addComponent(statusLabel)
            .panel.let { add(it, BorderLayout.NORTH) }
    }

    init {
        populateCombos()
        applyMetadataDefaults()
        wireSync()
    }

    private fun populateCombos() {
        metadata ?: return
        metadata.language?.values?.map { it.id }?.forEach { languageCombo.addItem(it) }
        metadata.bootVersion?.values?.map { it.id }?.forEach { bootVersionCombo.addItem(it) }
        metadata.javaVersion?.values?.map { it.id }?.forEach { javaVersionCombo.addItem(it) }
        metadata.packaging?.values?.map { it.id }?.forEach { packagingCombo.addItem(it) }
    }

    private fun applyMetadataDefaults() {
        metadata ?: return
        metadata.language?.default?.let { languageCombo.selectedItem = it }
        metadata.bootVersion?.default?.let { bootVersionCombo.selectedItem = it }
        metadata.javaVersion?.default?.let { javaVersionCombo.selectedItem = it }
        metadata.packaging?.default?.let { packagingCombo.selectedItem = it }
        metadata.groupId?.default?.let { groupIdField.text = it }
        metadata.artifactId?.default?.let { artifactIdField.text = it }
        metadata.name?.default?.let { nameField.text = it }
        metadata.description?.default?.let { descriptionField.text = it }
        metadata.packageName?.default?.let { packageNameField.text = it }
    }

    private fun wireSync() {
        artifactIdField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) = onArtifactIdChanged()
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) = onArtifactIdChanged()
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) = onArtifactIdChanged()
        })
        nameField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) { nameEditedManually = true }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) { nameEditedManually = true }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) { nameEditedManually = true }
        })
        packageNameField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) { packageNameEditedManually = true }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) { packageNameEditedManually = true }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) { packageNameEditedManually = true }
        })
    }

    private fun onArtifactIdChanged() {
        val artifactId = artifactIdField.text
        if (!nameEditedManually) nameField.text = artifactId
        if (!packageNameEditedManually) {
            val group = groupIdField.text.trim()
            packageNameField.text = if (group.isNotEmpty()) "$group.$artifactId" else artifactId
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
        state.name = nameField.text.trim()
        state.description = descriptionField.text.trim()
        state.packageName = packageNameField.text.trim()
        state.metadata = metadata
        state.groups = metadata?.dependencies?.values ?: emptyList()
    }

    override fun validate(): Boolean {
        val errors = mutableListOf<String>()
        if (!ProjectFields.isValidGroupId(state.groupId)) errors += "Group ID must match [a-zA-Z0-9._-]+"
        if (!ProjectFields.isValidArtifactId(state.artifactId)) errors += "Artifact ID must match [a-zA-Z0-9._-]+"
        if (!ProjectFields.isValidName(state.name)) errors += "Name must not be blank"
        if (!ProjectFields.isValidPackageName(state.packageName)) errors += "Package name must match [a-zA-Z0-9._-]+"
        if (!ProjectFields.isValidDescription(state.description)) errors += "Description must not be blank"
        if (metadata == null) errors += "Metadata unavailable; cannot continue"
        statusLabel.text = errors.joinToString("  •  ")
        if (errors.isNotEmpty()) {
            JBPopupFactory.getInstance().createHtmlTextBalloonBuilder(
                errors.joinToString("<br>"), MessageType.ERROR, null
            ).createBalloon().showInCenterOf(mainPanel)
            return false
        }
        return true
    }
}

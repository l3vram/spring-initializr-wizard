package io.springinitio.initializr.ui

import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import io.springinitio.initializr.client.DependencyDescriptor
import io.springinitio.initializr.client.DependencyGroup
import java.awt.BorderLayout
import java.awt.Color
import java.awt.FlowLayout
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.BoxLayout

class DependenciesStep(
    private val state: WizardState
) : ModuleWizardStep() {

    private val filterField = JBTextField().apply {
        emptyText.text = "Filter dependencies..."
    }
    private val countLabel = JBLabel("0 dependencies selected")
    private val groupsPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
    }
    private val scrollPane = JBScrollPane(groupsPanel)

    private val mainPanel: JPanel = JPanel(BorderLayout()).apply {
        val top = FormBuilder.createFormBuilder()
            .addLabeledComponent("Filter:", filterField)
            .panel
        add(top, BorderLayout.NORTH)
        add(scrollPane, BorderLayout.CENTER)
        add(countLabel, BorderLayout.SOUTH)
    }

    private val checkBoxes = mutableListOf<Pair<DependencyDescriptor, JCheckBox>>()
    private val sectionPanels = mutableListOf<GroupSection>()
    private var built = false
    private var currentFilter = ""

    init {
        filterField.addKeyListener(object : KeyAdapter() {
            override fun keyReleased(e: KeyEvent?) {
                currentFilter = filterField.text.trim().lowercase()
                applyFilter()
            }
        })
    }

    override fun getComponent(): JComponent {
        if (!built) {
            buildSections()
            built = true
        }
        applyFilter()
        return mainPanel
    }

    private fun groups(): List<DependencyGroup> =
        state.metadata?.dependencies?.values ?: state.groups

    private fun buildSections() {
        groupsPanel.removeAll()
        checkBoxes.clear()
        sectionPanels.clear()
        for (group in groups()) {
            val body = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
            }
            for (dep in group.values) {
                val cb = JCheckBox(dep.name).apply {
                    toolTipText = dep.description
                    isSelected = state.selectedDependencies.contains(dep.id)
                    addActionListener { updateCount() }
                }
                checkBoxes.add(dep to cb)
                body.add(cb)
            }
            val header = JBLabel(group.name).apply {
                foreground = Color.BLUE
                cursor = java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
            }
            val section = GroupSection(group.name, header, body, group.values, collapsed = false)
            header.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent?) {
                    section.collapsed = !section.collapsed
                    body.isVisible = !section.collapsed
                    mainPanel.revalidate()
                    mainPanel.repaint()
                }
            })
            val sectionPanel = JPanel(BorderLayout()).apply {
                add(header, BorderLayout.NORTH)
                add(body, BorderLayout.CENTER)
            }
            section.panel = sectionPanel
            sectionPanels.add(section)
            groupsPanel.add(sectionPanel)
        }
        updateCount()
    }

    private fun applyFilter() {
        if (!built) return
        val filter = currentFilter
        for (section in sectionPanels) {
            var visibleCount = 0
            for (dep in section.deps) {
                val cb = checkBoxes.find { it.first.id == dep.id }?.second ?: continue
                val match = filter.isEmpty() ||
                    dep.name.lowercase().contains(filter) ||
                    (dep.description?.lowercase()?.contains(filter) ?: false) ||
                    section.name.lowercase().contains(filter)
                cb.isVisible = match
                if (match) visibleCount++
            }
            section.panel?.isVisible = visibleCount > 0
            if (filter.isNotEmpty() && visibleCount > 0) {
                section.collapsed = false
                section.body?.isVisible = true
            }
        }
        mainPanel.revalidate()
        mainPanel.repaint()
    }

    private fun updateCount() {
        val selected = checkBoxes.count { it.second.isSelected }
        countLabel.text = "$selected dependencies selected"
    }

    override fun updateDataModel() {
        state.selectedDependencies.clear()
        for ((dep, cb) in checkBoxes) {
            if (cb.isSelected) state.selectedDependencies.add(dep.id)
        }
        updateCount()
    }

    override fun getPreferredFocusedComponent(): JComponent = filterField

    private data class GroupSection(
        val name: String,
        val header: JBLabel,
        val body: JPanel,
        val deps: List<DependencyDescriptor>,
        var collapsed: Boolean
    ) {
        var panel: JPanel? = null
    }
}

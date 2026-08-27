package io.springinitio.initializr.ui

import com.intellij.ide.util.projectWizard.ModuleWizardStep
import com.intellij.ui.CollectionListModel
import com.intellij.ui.IdeBorderFactory
import com.intellij.ui.JBColor
import com.intellij.ui.OnePixelSplitter
import com.intellij.ui.SearchTextField
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Font
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.KeyStroke
import javax.swing.ListCellRenderer
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants

internal data class DepItem(
    val id: String,
    val name: String,
    val description: String?,
    val groupName: String
)

internal fun filterDependencies(items: List<DepItem>, query: String): List<DepItem> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return items
    val terms = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return items
    return items.filter { item ->
        val haystacks = listOf(item.name, item.description ?: "", item.groupName).map { it.lowercase() }
        terms.all { term -> haystacks.any { it.contains(term) } }
    }
}

class DependenciesStep(
    private val state: WizardState
) : ModuleWizardStep() {

    private var allItems: List<DepItem> = emptyList()
    private var itemsById: Map<String, DepItem> = emptyMap()
    private val chosen = LinkedHashSet<String>()

    private val searchField = SearchTextField(false)

    private val resultsModel = CollectionListModel<DepItem>()
    private val resultsList = JBList(resultsModel).apply {
        selectionMode = ListSelectionModel.SINGLE_SELECTION
    }

    private val selectedModel = CollectionListModel<DepItem>()
    private val selectedList = JBList(selectedModel).apply {
        selectionMode = ListSelectionModel.SINGLE_SELECTION
    }

    private val countLabel = JBLabel("0 dependencies selected").apply {
        border = JBUI.Borders.empty(4, 6)
    }

    private val emptyLabel = JBLabel("No dependencies selected", SwingConstants.CENTER).apply {
        foreground = JBColor.GRAY
    }

    private val rightCardLayout = CardLayout()
    private val rightCardsPanel = JPanel(rightCardLayout).apply {
        add(JBScrollPane(selectedList), CARD_LIST)
        add(emptyLabel, CARD_EMPTY)
    }

    private val leftPanel = JPanel(BorderLayout()).apply {
        border = IdeBorderFactory.createTitledBorder("Available dependencies", false)
        add(searchField, BorderLayout.NORTH)
        add(JBScrollPane(resultsList), BorderLayout.CENTER)
    }

    private val rightPanel = JPanel(BorderLayout()).apply {
        border = IdeBorderFactory.createTitledBorder("Selected dependencies (0)", false)
        add(rightCardsPanel, BorderLayout.CENTER)
    }

    private val splitter = OnePixelSplitter(false, 0.62f).apply {
        firstComponent = leftPanel
        secondComponent = rightPanel
    }

    private val rootPanel: JPanel = JPanel(BorderLayout()).apply {
        border = JBUI.Borders.empty(8, 10)
        add(splitter, BorderLayout.CENTER)
        add(countLabel, BorderLayout.SOUTH)
        preferredSize = JBUI.size(720, 420)
    }

    init {
        resultsList.cellRenderer = ResultsRenderer()
        selectedList.cellRenderer = SelectedRenderer()

        resultsList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) {
                    val idx = resultsList.locationToIndex(e.point)
                    if (idx >= 0) {
                        resultsList.selectedIndex = idx
                        toggleChosen(resultsModel.getElementAt(idx))
                    }
                }
            }
        })
        resultsList.registerKeyboardAction(
            { toggleSelectedResult() },
            KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0),
            JComponent.WHEN_FOCUSED
        )
        resultsList.registerKeyboardAction(
            { toggleSelectedResult() },
            KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0),
            JComponent.WHEN_FOCUSED
        )

        selectedList.toolTipText = "Click × to remove, or press Delete"
        selectedList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                val idx = selectedList.locationToIndex(e.point)
                if (idx < 0) return
                val bounds = selectedList.getCellBounds(idx, idx) ?: return
                if (!bounds.contains(e.point)) return
                val inRemoveZone = e.point.x >= bounds.x + bounds.width - JBUI.scale(REMOVE_ZONE_WIDTH)
                if (inRemoveZone || e.clickCount == 2) {
                    toggleChosen(selectedModel.getElementAt(idx))
                }
            }
        })
        val removeAction = { toggleSelectedInSelectedList() }
        selectedList.registerKeyboardAction(
            { removeAction() },
            KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0),
            JComponent.WHEN_FOCUSED
        )
        selectedList.registerKeyboardAction(
            { removeAction() },
            KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0),
            JComponent.WHEN_FOCUSED
        )

        searchField.addDocumentListener(object : com.intellij.ui.DocumentAdapter() {
            override fun textChanged(e: javax.swing.event.DocumentEvent) {
                applyFilter()
            }
        })

        // Keep focus in the search field while navigating/toggling results.
        searchField.textEditor.registerKeyboardAction(
            { moveResultsSelection(1) },
            KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0),
            JComponent.WHEN_FOCUSED
        )
        searchField.textEditor.registerKeyboardAction(
            { moveResultsSelection(-1) },
            KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0),
            JComponent.WHEN_FOCUSED
        )
        searchField.textEditor.registerKeyboardAction(
            { toggleSelectedResult() },
            KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0),
            JComponent.WHEN_FOCUSED
        )
    }

    private fun moveResultsSelection(delta: Int) {
        val size = resultsModel.size
        if (size == 0) return
        val current = resultsList.selectedIndex
        val next = if (current < 0) 0 else (current + delta).coerceIn(0, size - 1)
        resultsList.selectedIndex = next
        resultsList.ensureIndexIsVisible(next)
    }

    private fun toggleSelectedResult() {
        val idx = resultsList.selectedIndex
        if (idx >= 0) toggleChosen(resultsModel.getElementAt(idx))
    }

    private fun toggleSelectedInSelectedList() {
        val idx = selectedList.selectedIndex
        if (idx >= 0) toggleChosen(selectedModel.getElementAt(idx))
    }

    private fun toggleChosen(item: DepItem) {
        if (!chosen.add(item.id)) {
            chosen.remove(item.id)
        }
        refreshViews()
    }

    private fun flattenFromState(): List<DepItem> {
        val groups = state.metadata?.dependencies?.values ?: state.groups
        return groups.flatMap { group ->
            group.values.map { dep ->
                DepItem(dep.id, dep.name, dep.description, group.name)
            }
        }
    }

    private fun applyFilter() {
        val selectedIdBefore = resultsList.selectedIndex.let { if (it >= 0) resultsModel.getElementAt(it).id else null }
        val filtered = filterDependencies(allItems, searchField.text)
        resultsModel.replaceAll(filtered)
        if (filtered.isNotEmpty()) {
            val restoreIdx = selectedIdBefore?.let { id -> filtered.indexOfFirst { it.id == id } } ?: -1
            resultsList.selectedIndex = if (restoreIdx >= 0) restoreIdx else 0
        }
    }

    private fun refreshViews() {
        val ordered = chosen.mapNotNull { itemsById[it] }
        selectedModel.replaceAll(ordered)
        resultsList.repaint()

        rightPanel.border = IdeBorderFactory.createTitledBorder("Selected dependencies (${chosen.size})", false)

        countLabel.text = when (chosen.size) {
            1 -> "1 dependency selected"
            else -> "${chosen.size} dependencies selected"
        }

        rightCardLayout.show(rightCardsPanel, if (chosen.isEmpty()) CARD_EMPTY else CARD_LIST)
    }

    override fun updateStep() {
        val items = flattenFromState()
        if (items.map { it.id } != allItems.map { it.id }) {
            allItems = items
            itemsById = items.associateBy { it.id }
        }
        chosen.retainAll(itemsById.keys)
        for (id in state.selectedDependencies) if (id in itemsById) chosen.add(id)
        applyFilter()
        refreshViews()
    }

    override fun getComponent(): JComponent = rootPanel

    override fun updateDataModel() {
        state.selectedDependencies.clear()
        state.selectedDependencies.addAll(chosen)
    }

    override fun getPreferredFocusedComponent(): JComponent = searchField

    private inner class ResultsRenderer : ListCellRenderer<DepItem> {
        private val panel = JPanel(BorderLayout())
        private val textPanel = JPanel().apply { layout = BoxLayout(this, BoxLayout.Y_AXIS) }
        private val checkLabel = JBLabel("")
        private val nameLabel = JBLabel()
        private val detailLabel = JBLabel()

        init {
            checkLabel.isOpaque = false
            nameLabel.isOpaque = false
            detailLabel.isOpaque = false
            nameLabel.font = nameLabel.font.deriveFont(Font.BOLD)
            detailLabel.font = detailLabel.font.deriveFont(detailLabel.font.size2D - 1f)
            textPanel.isOpaque = false
            textPanel.add(nameLabel)
            textPanel.add(detailLabel)
            panel.isOpaque = true
            panel.border = JBUI.Borders.empty(4, 6)
            panel.add(checkLabel, BorderLayout.WEST)
            panel.add(textPanel, BorderLayout.CENTER)
        }

        override fun getListCellRendererComponent(
            list: javax.swing.JList<out DepItem>,
            value: DepItem,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean
        ): java.awt.Component {
            val isChosen = chosen.contains(value.id)
            checkLabel.text = if (isChosen) "✓ " else "   "
            nameLabel.text = value.name
            val desc = value.description ?: ""
            detailLabel.text = if (desc.isNotEmpty()) "$desc  ·  ${value.groupName}" else value.groupName

            if (isSelected) {
                panel.background = list.selectionBackground
                nameLabel.foreground = list.selectionForeground
                detailLabel.foreground = list.selectionForeground
                checkLabel.foreground = list.selectionForeground
            } else {
                panel.background = list.background
                nameLabel.foreground = list.foreground
                detailLabel.foreground = JBColor.GRAY
                checkLabel.foreground = list.foreground
            }
            return panel
        }
    }

    private inner class SelectedRenderer : ListCellRenderer<DepItem> {
        private val panel = JPanel(BorderLayout())
        private val textPanel = JPanel().apply { layout = BoxLayout(this, BoxLayout.Y_AXIS) }
        private val nameLabel = JBLabel()
        private val groupLabel = JBLabel()
        private val removeLabel = JBLabel("×")

        init {
            nameLabel.isOpaque = false
            groupLabel.isOpaque = false
            removeLabel.isOpaque = false
            nameLabel.font = nameLabel.font.deriveFont(Font.BOLD)
            groupLabel.font = groupLabel.font.deriveFont(groupLabel.font.size2D - 1f)
            removeLabel.border = JBUI.Borders.empty(0, 8)
            textPanel.isOpaque = false
            textPanel.add(nameLabel)
            textPanel.add(groupLabel)
            panel.isOpaque = true
            panel.border = JBUI.Borders.empty(4, 6)
            panel.add(textPanel, BorderLayout.CENTER)
            panel.add(removeLabel, BorderLayout.EAST)
        }

        override fun getListCellRendererComponent(
            list: javax.swing.JList<out DepItem>,
            value: DepItem,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean
        ): java.awt.Component {
            nameLabel.text = value.name
            groupLabel.text = value.groupName

            if (isSelected) {
                panel.background = list.selectionBackground
                nameLabel.foreground = list.selectionForeground
                groupLabel.foreground = list.selectionForeground
                removeLabel.foreground = list.selectionForeground
            } else {
                panel.background = list.background
                nameLabel.foreground = list.foreground
                groupLabel.foreground = JBColor.GRAY
                removeLabel.foreground = JBColor.GRAY
            }
            return panel
        }
    }

    companion object {
        private const val CARD_LIST = "list"
        private const val CARD_EMPTY = "empty"
        private const val REMOVE_ZONE_WIDTH = 28
    }
}

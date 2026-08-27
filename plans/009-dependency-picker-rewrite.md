# Plan 009 — Rewrite the dependency picker as a real search + selected panel

Role: frontend-dev · Tier: sonnet · Deps: none

## Context (recon — do not rediscover)

- IntelliJ Platform plugin, Kotlin, Gradle KTS, JVM 17. Build: `./gradlew compileKotlin test buildPlugin`.
- Target IDE baseline: `sinceBuild = 241` (IntelliJ 2024.1). Do not use APIs newer than 2024.1.
- File you own: `src/main/kotlin/io/springinitio/initializr/ui/DependenciesStep.kt` (full rewrite).
- You may ADD: `src/test/kotlin/io/springinitio/initializr/ui/DependencyFilterTest.kt`.
- Files you must NOT touch: `SettingsStep.kt`, `ProjectFields.kt`, `WizardState.kt`,
  `SpringInitializrModuleBuilder.kt`, `InitializrClient.kt`, `InitializrModels.kt`,
  `ProjectGenerator.kt`, `README.md`. A sibling plan owns several of those.

## Existing data model (read-only, already exists — do not modify)

```kotlin
// io.springinitio.initializr.client
data class DependencyGroup(val id: String?, val name: String, val values: List<DependencyDescriptor>)
data class DependencyDescriptor(val id: String, val name: String, val description: String?)

// io.springinitio.initializr.ui.WizardState
var metadata: InitializrMetadata?             // metadata.dependencies?.values : List<DependencyGroup>
var groups: List<DependencyGroup>
val selectedDependencies: LinkedHashSet<String>   // dependency ids
```

## THE BUGS BEING FIXED — understand these before writing code

**BUG A (root cause — the picker is permanently empty).** The current step builds its
checkbox list lazily inside `getComponent()`, latched by a `built` flag:

```kotlin
override fun getComponent(): JComponent {
    if (!built) { buildSections(); built = true }
    applyFilter()
    return mainPanel
}
```

The IntelliJ wizard calls `getComponent()` on every step while assembling the dialog —
BEFORE `SettingsStep.updateDataModel()` has written `state.metadata`. So `groups()` returns
an empty list, `built` latches to `true`, and the list stays empty forever. The user
reports "the filter doesn't work"; the real defect is that there is nothing to filter.

**Fix**: never latch. Override `updateStep()` — the `ModuleWizardStep` hook the wizard calls
each time the step becomes visible — and rebuild the model from `state` there. Keep
`getComponent()` a pure getter that returns the already-constructed panel and does no
model building.

**BUG B.** The filter listens with `KeyListener.keyReleased`, which does not fire for
mouse paste, IME composition, or programmatic clears. **Fix**: use a `DocumentListener` on
the search field's document.

**BUG C.** Clearing the filter never restores `body.isVisible` for sections the user had
collapsed. The rewrite drops the collapsible-section model entirely, so this disappears.

## Target UX (approved by the user — build exactly this)

Side-by-side split. Left: search + results. Right: the selected dependencies.

```
┌─ Search: [ web____________ ] ──┬─ Selected (3) ─────────┐
│ ✓ Spring Web              │ Spring Web            ×│
│   Build web, REST apps    │   Web                  │
│   Web                     │                        │
│                           │ Spring Data JPA       ×│
│   Spring Reactive Web     │   SQL                  │
│   Build reactive apps     │   ...                  │
└───────────────────────────┴────────────────────────┘
 3 dependencies selected
```

Approved decision: a dependency that is already selected STAYS in the results list,
rendered with a leading `✓`. Toggling it again removes it. Results must not reorder or
jump when the user selects something.

## Implementation

Use only IntelliJ Platform + Swing APIs available at 2024.1:
`com.intellij.ui.SearchTextField`, `com.intellij.ui.components.JBList`,
`com.intellij.ui.components.JBScrollPane`, `com.intellij.ui.components.JBLabel`,
`com.intellij.ui.CollectionListModel`, `com.intellij.ui.OnePixelSplitter`,
`com.intellij.ui.IdeBorderFactory`, `com.intellij.util.ui.JBUI`,
`com.intellij.ui.JBColor`.

### 1. Row model

```kotlin
internal data class DepItem(
    val id: String,
    val name: String,
    val description: String?,
    val groupName: String
)
```

Build `allItems: List<DepItem>` by flattening `state.metadata?.dependencies?.values
?: state.groups`, carrying each group's `name` down into its dependencies. Preserve server
order — do not sort.

### 2. Pure filter function — MUST be a top-level/internal testable function

```kotlin
internal fun filterDependencies(items: List<DepItem>, query: String): List<DepItem>
```

- blank/whitespace query -> return `items` unchanged
- otherwise lowercase the trimmed query and split it on whitespace into terms
- an item matches when EVERY term is contained (case-insensitive) in any of:
  `name`, `description ?: ""`, `groupName`
- preserve input order

Keep this function free of Swing so it can be unit-tested without a platform fixture.

### 3. Layout

- `OnePixelSplitter(false, 0.62f)` — `false` = horizontal split (left/right).
- LEFT panel `JPanel(BorderLayout())`:
  - NORTH: `SearchTextField` (it already renders the magnifier + clear button).
  - CENTER: `JBScrollPane(resultsList)`.
  - border: `IdeBorderFactory.createTitledBorder("Available dependencies", false)`.
- RIGHT panel `JPanel(BorderLayout())`:
  - CENTER: `JBScrollPane(selectedList)`.
  - border: `IdeBorderFactory.createTitledBorder("Selected dependencies", false)` — update
    the title text to `"Selected dependencies (N)"` on every change.
- Root `JPanel(BorderLayout())`: splitter CENTER, `countLabel` SOUTH.
- Give the root panel `preferredSize = JBUI.size(720, 420)`.

### 4. Results list

- `JBList<DepItem>` backed by `CollectionListModel<DepItem>`.
- `selectionMode = ListSelectionModel.SINGLE_SELECTION` (selection here means "cursor", not
  "chosen" — chosen-ness lives in `chosen: LinkedHashSet<String>`).
- **Two-line renderer** implementing `ListCellRenderer<DepItem>`. Build it as a reusable
  `JPanel(BorderLayout())` with two `JBLabel`s stacked in a `BoxLayout` Y_AXIS, plus a
  leading check label:
  - line 1: `"✓ "` prefix label (text `"✓"` when chosen, `" "` when not) + name in
    `font.deriveFont(Font.BOLD)`
  - line 2: `description ?: ""` then `"  ·  " + groupName`, in a smaller font
    (`font.deriveFont(font.size2D - 1f)`)
  - When the row is selected: `background = list.selectionBackground`, and BOTH labels get
    `foreground = list.selectionForeground`. When not selected:
    `background = list.background`, name label `list.foreground`, second line
    `JBColor.GRAY`. Set `isOpaque = true` on the panel and `isOpaque = false` on the labels.
  - Add `border = JBUI.Borders.empty(4, 6)`.
  - Truncate nothing — let the scroll pane handle width.
- **Toggle actions**, all calling one `toggleChosen(item: DepItem)`:
  - double-click on a row (`MouseAdapter.mouseClicked` with `e.clickCount == 2`)
  - `Enter` key
  - `Space` key
  For the keys, register with
  `resultsList.registerKeyboardAction({ ... }, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), JComponent.WHEN_FOCUSED)`
  (and the same for `VK_SPACE`).
- **Search field must keep focus while filtering.** Wire `Down`/`Up` on the SearchTextField
  to move `resultsList.selectedIndex` without stealing focus, and `Enter` on the
  SearchTextField to toggle the currently selected row. This is what makes it feel like a
  real search box. Use
  `searchField.textEditor.registerKeyboardAction(...)` for these three keystrokes.

### 5. Selected list

- `JBList<DepItem>` backed by its own `CollectionListModel<DepItem>`.
- Renderer: same two-line shape, but line 1 is the name (bold) with a trailing `"×"` label
  in `BorderLayout.EAST`, and line 2 is just `groupName` in `JBColor.GRAY`.
- Remove interactions: double-click a row, or press `Delete`/`Backspace`
  (`VK_DELETE`, `VK_BACK_SPACE`). Both call `toggleChosen` with that item.
- Empty state: when nothing is chosen, show a `JBLabel("No dependencies selected")` with
  `foreground = JBColor.GRAY` centered in the right panel instead of the scroll pane.
  Swap the two with a `CardLayout` or by `removeAll()` + `revalidate()`.

### 6. Single source of truth + refresh

```kotlin
private val chosen = LinkedHashSet<String>()   // dependency ids, insertion-ordered
```

`toggleChosen(item)`: add/remove `item.id` in `chosen`, then call `refreshViews()`.

`refreshViews()`:
- rebuild the selected list model from `chosen` mapped through an `id -> DepItem` index,
  preserving `chosen` insertion order
- repaint the results list so the `✓` marks update (`resultsList.repaint()`) — do NOT
  rebuild the results model here, or the list will jump under the user's cursor
- update the right panel's titled-border text and the `countLabel`
- swap the empty state in/out

`applyFilter()`: rebuild the results `CollectionListModel` from
`filterDependencies(allItems, searchField.text)`; if the model is non-empty and nothing is
selected, set `selectedIndex = 0`.

### 7. Lifecycle — the actual fix for BUG A

```kotlin
override fun updateStep() {
    val items = flattenFromState()
    if (items.map { it.id } != allItems.map { it.id }) {
        allItems = items
        itemsById = items.associateBy { it.id }
    }
    // adopt selections made elsewhere / on a previous visit
    chosen.retainAll(itemsById.keys)
    for (id in state.selectedDependencies) if (id in itemsById) chosen.add(id)
    applyFilter()
    refreshViews()
}

override fun getComponent(): JComponent = rootPanel   // pure getter, no building
```

- `allItems` and `itemsById` are `private var`, initialised to empty.
- Remove the `built` flag entirely.
- `getPreferredFocusedComponent()` returns `searchField` (so the user can type immediately).

`updateDataModel()`:
```kotlin
state.selectedDependencies.clear()
state.selectedDependencies.addAll(chosen)
```

`validate()`: do NOT override. Zero dependencies is a legal Initializr request.

### 8. Count label

`countLabel.text` = `"1 dependency selected"` when exactly one, otherwise
`"N dependencies selected"`. Give it `border = JBUI.Borders.empty(4, 6)`.

## Tests — `DependencyFilterTest.kt` (new)

Pure JUnit 5, no platform fixture, no Swing instantiation. Build a small fixture list of
`DepItem`s spanning at least two groups. Assert:

- blank query returns all items, in the original order
- `"   "` (whitespace only) returns all items
- query matching a NAME returns only those items
- query matching a DESCRIPTION returns the item whose name does not match
- query matching a GROUP NAME returns every item in that group
- matching is case-insensitive (`"WEB"` == `"web"`)
- a multi-term query (`"spring web"`) requires ALL terms — an item matching only one term
  is excluded
- an item with a `null` description does not throw and is still matched by name/group
- a query matching nothing returns an empty list
- results preserve input order

Do NOT instantiate `DependenciesStep` in a test — it needs the platform fixture.

## Done criteria (run all three; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
./gradlew buildPlugin -q
```

Then confirm by reading your final `DependenciesStep.kt`:
- no `built` flag anywhere
- `updateStep()` is overridden and does the model rebuild
- `getComponent()` contains no build logic
- no `KeyListener` is used for the search field (must be a `DocumentListener`)

## STOP conditions

- If `OnePixelSplitter` or `SearchTextField` is unavailable at `sinceBuild = 241`, stop and
  report — do not silently substitute a different container.
- If `buildPlugin` fails for a reason you cannot trace to your own edits, stop and report
  the exact error.

## Git workflow

Commit in the worktree:
`feat(deps): searchable dependency picker with selected panel (plan 009)`

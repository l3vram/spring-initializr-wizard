# Plan 013 — UI polish: padding, clickable ×, verified-URL persistence

Role: frontend-dev · Tier: sonnet · Deps: none

## Context (recon — do not rediscover)

- IntelliJ Platform plugin, Kotlin, Gradle KTS, JVM 17. `sinceBuild = 241`.
- Build: `./gradlew compileKotlin test buildPlugin` — currently green, 38 tests pass.
- Files you own:
  - `src/main/kotlin/io/springinitio/initializr/ui/SettingsStep.kt`
  - `src/main/kotlin/io/springinitio/initializr/ui/DependenciesStep.kt`
- Touch nothing else. No test file changes are required by this plan; all 38 existing tests
  must keep passing untouched.

---

## FINDING A — form fields are glued to the dialog edges

`SettingsStep.mainPanel` is a `JPanel(BorderLayout())` with NO border, and the FormBuilder
panel is added straight into `BorderLayout.NORTH`. Every label and field therefore sits
flush against the dialog frame. The user reported this directly.

**Fix**, all inside the `mainPanel` initialiser:

1. Give the panel breathing room:
   `border = JBUI.Borders.empty(12, 16)`
2. Give the Reload button a gap so it does not touch the URL field. In `serverUrlPanel`:
   `reloadButton.border = JBUI.Borders.emptyLeft(8)` is NOT reliable on all LaFs — instead
   wrap it: put `reloadButton` inside a `JPanel(BorderLayout()).apply { border = JBUI.Borders.emptyLeft(8); add(reloadButton, BorderLayout.CENTER) }`
   and add THAT to `BorderLayout.EAST`.
3. Separate the status label from the last field:
   `statusLabel.border = JBUI.Borders.emptyTop(10)`

Add `import com.intellij.util.ui.JBUI`.

## FINDING B — `statusLabel` uses a raw AWT colour that ignores the IDE theme

`private val statusLabel = JBLabel().apply { foreground = java.awt.Color.RED }`

`java.awt.Color.RED` is a fixed value; on the Darcula/dark themes it renders as a harsh,
low-contrast red that does not match the IDE's error colour.

**Fix**: use the theme-aware colour:

```kotlin
private val statusLabel = JBLabel().apply {
    foreground = com.intellij.ui.JBColor.RED
    border = JBUI.Borders.emptyTop(10)
}
```

Prefer a proper `import com.intellij.ui.JBColor` over the fully-qualified form.

## FINDING C — the dependency panel is also flush to the edges

`DependenciesStep.rootPanel` sets `preferredSize` but no border, so the split panel touches
the dialog frame.

**Fix**: in the `rootPanel` initialiser add
`border = JBUI.Borders.empty(8, 10)`.
`JBUI` is already imported in that file.

---

## FINDING D — the `×` in the selected list is an affordance that lies

`DependenciesStep.SelectedRenderer` draws a `×` label in `BorderLayout.EAST` of every
selected row. A renderer is only a rubber stamp — it receives no events, so clicking the `×`
does nothing. Removal currently requires a double-click anywhere on the row, or Delete.
Users click the `×` first; it must work.

**Fix**: replace the existing `selectedList.addMouseListener` block with one that also
handles single clicks landing in the `×` hit zone:

```kotlin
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
```

Add `private const val REMOVE_ZONE_WIDTH = 28` to the existing `companion object` alongside
`CARD_LIST` / `CARD_EMPTY`.

**The `bounds.contains(e.point)` guard is required and must not be dropped**:
`locationToIndex` returns the NEAREST row even when the click lands in empty space below the
last item, so without it, clicking blank area would silently remove the last dependency.

Make the affordance discoverable:
- `selectedList.toolTipText = "Click × to remove, or press Delete"`
- in `SelectedRenderer.init`, give the `×` room: `removeLabel.border = JBUI.Borders.empty(0, 8)`

---

## FINDING E — an unvalidated server URL gets persisted

`SettingsStep.updateDataModel()` ends with an unconditional:

```kotlin
InitializrSettings.getInstance().serverUrl = state.serverUrl
```

That runs whenever the user leaves the step, whether or not the URL was ever proven to work.
Failure mode: the user types a typo into the Server URL field and never presses Reload. The
previously fetched metadata is still in memory, so `validate()` passes and Next works — but
the typo is now persisted, and `commitModule` generates against it. Next time the wizard
opens, the initial fetch targets the broken server.

**Fix**:

1. Add a field tracking the last URL proven good, next to the other `private var`s:

```kotlin
private var verifiedServerUrl: String = initialServerUrl.trim().removeSuffix("/")
```

2. If the initial metadata was NOT loaded, that seed is not proven. In the `init` block's
   existing `if (metadata == null) { ... }` branch, also set `verifiedServerUrl = ""`.

3. In the Reload success branch, replace `InitializrSettings.getInstance().serverUrl = url`
   with:

```kotlin
verifiedServerUrl = url
InitializrSettings.getInstance().serverUrl = url
```

4. In `updateDataModel()`, replace the unconditional persist with:

```kotlin
if (verifiedServerUrl.isNotEmpty() && state.serverUrl == verifiedServerUrl) {
    InitializrSettings.getInstance().serverUrl = verifiedServerUrl
}
```

5. Keep writing `state.serverUrl` from the field unconditionally — generation still uses what
   the user typed. Do not change that line. Also keep the existing
   `onProjectNameChanged(state.artifactId)` call at the end of `updateDataModel()`.

6. Make the mismatch explicit instead of silent. In `validate()`, BEFORE the existing checks,
   add to `errors`:

```kotlin
val typedUrl = serverUrlField.text.trim().removeSuffix("/")
if (typedUrl != verifiedServerUrl) {
    errors += "Server URL changed but not loaded - press Reload to apply it"
}
```

   Use a plain ASCII hyphen in that message, not an em dash. It flows through the existing
   HTML-escaping error path, so no extra formatting work is needed.

---

## Done criteria (run all three; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
./gradlew buildPlugin -q
```

All 38 existing tests must still pass, unmodified. Then confirm by reading the final files:
- `SettingsStep.kt` contains no `java.awt.Color.RED`
- `SettingsStep.kt` has no unconditional `InitializrSettings.getInstance().serverUrl =`
  inside `updateDataModel()`
- `DependenciesStep.kt` contains the `bounds.contains(e.point)` guard
- both `mainPanel` and `rootPanel` set a `JBUI.Borders` border

## STOP conditions

- If any existing test fails after FINDING E step 6, stop and report which — do not remove
  the check to make it pass.
- If `buildPlugin` fails for a reason you cannot trace to your own edits, stop and report the
  exact error.

## Git workflow

Commit in the worktree:
`fix(ui): pad forms, theme-aware error colour, clickable x, verified-URL persistence (plan 013)`

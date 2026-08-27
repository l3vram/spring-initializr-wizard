# Plan 011 — Two review findings from the 009/010 diffs

Role: frontend-dev · Tier: sonnet · Deps: none

## Context (recon — do not rediscover)

- IntelliJ Platform plugin, Kotlin, Gradle KTS, JVM 17. `sinceBuild = 241`.
- Build: `./gradlew compileKotlin test buildPlugin` — currently green, 37 tests pass.
- Files you own:
  - `src/main/kotlin/io/springinitio/initializr/ui/DependenciesStep.kt`
  - `src/main/kotlin/io/springinitio/initializr/ui/SettingsStep.kt`
- Touch nothing else.

---

## FINDING A — the `×` in the selected list is an affordance that lies

`DependenciesStep.SelectedRenderer` draws a `×` label in `BorderLayout.EAST` of every
selected row. A renderer is only a rubber stamp — it receives no events. Clicking the `×`
does nothing. Removal today requires a double-click anywhere on the row, or Delete.

Users will click the `×` first. It must work.

**Fix**: in the existing `selectedList.addMouseListener` block, handle SINGLE clicks that
land in the `×` hit zone, in addition to the existing double-click-anywhere behaviour.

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

Add `private const val REMOVE_ZONE_WIDTH = 28` to the existing `companion object`.

`locationToIndex` returns the nearest row even when the click is past the last row, which is
why the `bounds.contains(e.point)` check above is required — without it, clicking empty
space below the list would remove the last item. Keep that check.

Also make the affordance discoverable:
- give `selectedList` a hand cursor is NOT appropriate (it would apply to the whole row);
  instead set a tooltip on the list:
  `selectedList.toolTipText = "Click × to remove, or press Delete"`
- in `SelectedRenderer.init`, give `removeLabel` a little breathing room:
  `removeLabel.border = JBUI.Borders.empty(0, 8)`

---

## FINDING B — an unvalidated server URL gets persisted

`SettingsStep.updateDataModel()` ends with:

```kotlin
InitializrSettings.getInstance().serverUrl = state.serverUrl
```

That runs whenever the user leaves the step, regardless of whether the URL was ever proven
to work. Failure mode: the user types a typo into the Server URL field and never presses
Reload. The previously fetched metadata is still in memory, so `validate()` passes and Next
works — but the typo is now persisted, and `commitModule` generates against it. The next
time the wizard opens, the initial fetch targets the broken server.

Only a URL that has actually returned metadata should be remembered.

**Fix**:

1. Add a field tracking the last URL proven good:

```kotlin
private var verifiedServerUrl: String = initialServerUrl.trim().removeSuffix("/")
```

   Place it next to the other `private var` declarations. It seeds from the constructor
   parameter because that value either came from a successful previous session or is the
   default — and if the initial fetch succeeded, it is proven for this session too.

2. If the initial metadata was NOT loaded (`metadata == null` in `init`), the seeded value
   is not proven. In the `init` block's existing `if (metadata == null) { ... }` branch,
   also set `verifiedServerUrl = ""` so nothing unproven can be persisted.

3. In the Reload success branch, replace the existing
   `InitializrSettings.getInstance().serverUrl = url` with:

```kotlin
verifiedServerUrl = url
InitializrSettings.getInstance().serverUrl = url
```

   (Reload only reaches this branch when `fetchMetadata()` returned, so `url` is proven.)

4. In `updateDataModel()`, replace the unconditional persist with a guarded one:

```kotlin
if (verifiedServerUrl.isNotEmpty() && state.serverUrl == verifiedServerUrl) {
    InitializrSettings.getInstance().serverUrl = verifiedServerUrl
}
```

5. `state.serverUrl` itself must keep being written unconditionally from the field — the
   generation request still uses whatever the user typed. Do not change that line.

6. Add a hint so the user is not surprised. In `validate()`, BEFORE the existing error
   checks, add this to the `errors` list when the typed URL differs from the proven one:

```kotlin
val typedUrl = serverUrlField.text.trim().removeSuffix("/")
if (typedUrl != verifiedServerUrl) {
    errors += "Server URL changed but not loaded — press Reload to apply it"
}
```

   This makes the mismatch a blocking, explainable condition instead of a silent trap.
   It reuses the existing HTML-escaping error path, so no extra formatting work is needed.

---

## Done criteria (run all three; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
./gradlew buildPlugin -q
```

All 37 existing tests must still pass. Then confirm by reading the final files:
- `DependenciesStep.kt` contains the `bounds.contains(e.point)` guard
- `SettingsStep.kt` has no unconditional `InitializrSettings.getInstance().serverUrl =`
  inside `updateDataModel()`

## STOP conditions

- If adding FINDING B step 6's check makes any existing test fail, stop and report which.
- If `JBUI.scale` is not already imported in `DependenciesStep.kt`, add the import — that is
  expected, not a deviation.

## Git workflow

Commit in the worktree:
`fix(ui): make × clickable, persist only verified server URL (plan 011)`

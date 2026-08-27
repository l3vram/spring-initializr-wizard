# Plan 006 — Fix wizard wiring: validation, server URL, field sync, EDT

Role: frontend-dev · Tier: sonnet · Deps: 007

## Context (recon — do not rediscover)

- IntelliJ Platform plugin, Kotlin, Gradle KTS. Build: `./gradlew compileKotlin test`.
- Files you own in this plan:
  - `src/main/kotlin/io/springinitio/initializr/ui/SettingsStep.kt`
  - `src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt`
  - `src/main/kotlin/io/springinitio/initializr/ui/WizardState.kt`
  - `src/main/kotlin/io/springinitio/initializr/client/InitializrModels.kt`
  - `src/main/kotlin/io/springinitio/initializr/client/InitializrClient.kt`
- Files you must NOT touch: `ProjectFields.kt`, `FieldValidationTest.kt` (plan 007 owns
  them), `ProjectGenerator.kt`, `DependenciesStep.kt`, `README.md`.
- `ProjectFields` (already hardened by plan 007) exposes:
  `isValidGroupId`, `isValidArtifactId`, `isValidName`, `isValidPackageName`,
  `isValidDescription`, `isValidBootVersion`, `sanitizePackageName(String): String`,
  and `ID_PATTERN_TEXT: String`.

## BUG 1 (CRITICAL) — validate() reads unpopulated state

`SettingsStep.validate()` validates `state.groupId`, `state.artifactId`, etc. But `state` is
only populated in `updateDataModel()`, and the IntelliJ wizard calls `validate()` BEFORE
`updateDataModel()`. So every field reads `""` and all five errors fire at once:

```
Group ID must match [a-zA-Z0-9._-]+   Artifact ID must match [a-zA-Z0-9._-]+
Name must not be blank   Package name must match [a-zA-Z0-9._-]+
Description must not be blank
```

The wizard is unusable — no input can satisfy it. This is the headline fix.

**Fix**: `validate()` must read the Swing components directly (`groupIdField.text.trim()`,
etc.), never `state`. `state` stays a write-only sink populated by `updateDataModel()`.

## BUG 7 — validate() should throw ConfigurationException

Current code shows a balloon popup AND returns false: duplicated, non-standard UI.

**Fix**: throw `com.intellij.openapi.options.ConfigurationException(message)` with the
errors joined by `\n`. The wizard renders it correctly. Remove the `JBPopupFactory` /
`MessageType` balloon and their imports. Keep `statusLabel` updated with the same text as
an inline hint (set it before throwing; clear it to `""` on success).

Error message wording (use `ProjectFields.ID_PATTERN_TEXT` for the pattern literal):
- `"Group ID must match ${ProjectFields.ID_PATTERN_TEXT}"`
- `"Artifact ID must match ${ProjectFields.ID_PATTERN_TEXT}"`
- `"Name must not be blank"`
- `"Package name must be a valid Java package (letters, digits, _ separated by dots)"`
- `"Description must not be blank"`
- `"Select a Spring Boot version"` when `bootVersionCombo.selectedItem` is null/blank
- `"Metadata unavailable; check the server URL and press Reload"` when metadata is null

## BUG 3 — auto-sync flags are poisoned at init

`applyMetadataDefaults()` writes into `nameField` and `packageNameField`. Those writes fire
their own `DocumentListener`s, which set `nameEditedManually = true` and
`packageNameEditedManually = true` before the user has typed anything. The
artifactId -> name -> packageName sync therefore never works.

The same bug re-fires inside `onArtifactIdChanged()`: it writes `nameField.text`, which
trips the name listener.

**Fix**: add a private `var syncing = false` guard. Every programmatic write to a text field
goes through a helper:

```kotlin
private fun setProgrammatically(field: JBTextField, value: String) {
    syncing = true
    try { field.text = value } finally { syncing = false }
}
```

Every `DocumentListener` that sets an `*EditedManually` flag must early-return when
`syncing` is true. Use `setProgrammatically` in `applyMetadataDefaults()` and in
`onArtifactIdChanged()` / the new group-id handler.

Note: Swing `DocumentListener` callbacks are synchronous on the EDT for
`JTextField.setText`, so the flag guard is sufficient — no `invokeLater` needed.

## BUG 4 — Group ID changes do not re-sync the package name

There is no listener on `groupIdField`.

**Fix**: attach a `DocumentListener` to `groupIdField` that calls the same
`recomputeDerivedFields()` used by the artifact-id listener.

`recomputeDerivedFields()` behaviour:
- if `!nameEditedManually`: `setProgrammatically(nameField, artifactId)`
- if `!packageNameEditedManually`:
  `setProgrammatically(packageNameField, ProjectFields.sanitizePackageName(
      if (group.isNotEmpty()) "$group.$artifact" else artifact))`

Replace the existing `onArtifactIdChanged()` with this. Use it from both listeners.

## BUG 2 (CRITICAL) — the Server URL field is dead

`serverUrlField` is never read. `SpringInitializrModuleBuilder` constructs
`InitializrClient()` with the default base URL at line ~52 (`fetchMetadata`) and again at
line ~91 (`generate`). A user pointing at a self-hosted Initializr silently gets
start.spring.io. The README advertises this feature.

**Fix — approved UX: an explicit Reload button.**

1. Add `var serverUrl: String = "https://start.spring.io"` to `WizardState`.

2. In `SettingsStep`, place the server URL field and a `JButton("Reload")` side by side in a
   `JPanel(BorderLayout())` (field CENTER, button EAST) and pass that panel to
   `addLabeledComponent("Server base URL:", panel)`.

3. Make `metadata` a mutable `private var metadata: InitializrMetadata?` instead of a
   constructor `val`, so Reload can replace it. Keep the constructor parameter, assigning
   it to the var.

4. Reload handler:
   - read + trim the URL; if blank, set `statusLabel` to `"Server URL must not be blank"`
     and return
   - normalise: strip any trailing `/`
   - run the fetch through
     `ProgressManager.getInstance().runProcessWithProgressSynchronously({...},
     "Contacting Spring Initializr server…", true, null)` — same shape as the existing call
     in the module builder
   - on success: store into the `metadata` var, then re-run `populateCombos()` (clearing
     each combo with `removeAllItems()` first) and `applyMetadataDefaults()`, and set
     `statusLabel.text = ""`
   - on failure: leave the previous metadata in place and set
     `statusLabel.text = "Could not reach <url>: <message>"`
   - never throw out of the action listener

5. The combos and the "metadata unavailable" notice are currently built conditionally at
   construction time (`if (metadata == null)`). That cannot work with Reload. **Always add
   all combo rows to the form**; instead, when metadata is null, disable the combos
   (`isEnabled = false`) and show the notice in `statusLabel`. Re-enable them on a
   successful reload.

6. `updateDataModel()` must persist `state.serverUrl = serverUrlField.text.trim()
   .removeSuffix("/")` and `state.metadata = metadata`.

7. In `SpringInitializrModuleBuilder.commitModule`, construct the client from state:
   `InitializrClient(state.serverUrl.ifBlank { "https://start.spring.io" })`.
   Do the same wherever else a client is built for generation.

## BUG 5 — EDT violation in commitModule

`commitModule` calls `Messages.showErrorDialog(...)` from inside the
`runProcessWithProgressSynchronously` background lambda. Showing a modal dialog off the EDT
can deadlock the IDE.

**Fix**: inside the background lambda, only capture the failure — e.g. assign to a
`var failure: String? = null` declared outside the lambda — and rethrow/report AFTER the
progress call returns, on the calling thread. Show the dialog there via
`Messages.showErrorDialog(project, message, "Project Generation Failed")`.
Keep the existing behaviour of failing the module creation (throw after showing).

## BUG 8 — the `version` field is never sent

`InitializrMetadata` has `version: TextDefault?` but the wizard neither shows it nor sends
it, so every generated project gets the server default.

**Fix**:
1. Add `var version: String = "0.0.1-SNAPSHOT"` to `WizardState`.
2. Add `val versionField = JBTextField()` to `SettingsStep`, placed in the form between
   "Artifact ID:" and "Name:", labeled `"Version:"`.
3. `applyMetadataDefaults()` seeds it from `metadata.version?.default` via
   `setProgrammatically`.
4. `updateDataModel()` writes `state.version = versionField.text.trim()`.
5. Add `val version: String` to `GenerationRequest` (place it after `javaVersion`; give it
   no default so every construction site is checked by the compiler) and add
   `"version" to version` to `toForm()`.
6. `WizardState.toGenerationRequest()` passes
   `version = version.ifBlank { metadata?.version?.default ?: "0.0.1-SNAPSHOT" }`.
7. Validate in `validate()`: version must not be blank ->
   `"Version must not be blank"`.
8. `InitializrClient.generate` sends the form as-is — no change needed there beyond the
   model. Check `src/test/kotlin/io/springinitio/initializr/client/InitializrClientTest.kt`
   and `.../gen/ProjectGeneratorTest.kt` for `GenerationRequest(...)` construction sites and
   update them to pass a version; that is an allowed, required edit.

## Also — Accept header

In `InitializrClient.fetchMetadata`, add
`.header("Accept", "application/vnd.initializr.v2.2+json")` so the server returns the
client metadata format rather than HTML.

## Regression test — MANDATORY

Bug 1 slipped past CI because `FieldValidationTest` tests `ProjectFields` in isolation while
the defect lives in the wiring. Add
`src/test/kotlin/io/springinitio/initializr/ui/WizardStateTest.kt` covering the contract that
actually broke:

- `toGenerationRequest()` carries every field through: given a fully populated
  `WizardState`, the resulting `GenerationRequest.toForm()` contains the expected
  `groupId`, `artifactId`, `name`, `description`, `packageName`, `version`, and a
  comma-joined `dependencies`.
- empty `bootVersion` falls back to `metadata.bootVersion.default`.
- empty `javaVersion` falls back to `metadata.javaVersion.default`, then to `"17"`.
- empty `version` falls back to `"0.0.1-SNAPSHOT"`.
- `serverUrl` defaults to `https://start.spring.io`.

Do NOT try to instantiate `SettingsStep` in a plain JUnit test — it needs the IntelliJ
platform test fixture and Swing. Test `WizardState`/`GenerationRequest` only.

## Done criteria (run these; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
./gradlew buildPlugin -q
```

Additionally confirm by reading the final `SettingsStep.kt`:
- `validate()` contains no reference to `state.`
- no `JBPopupFactory` import remains
- every programmatic text write goes through `setProgrammatically`

## STOP conditions

- If `./gradlew buildPlugin` fails for a reason you cannot trace to your own edits, stop
  and report the exact error.
- If `ProjectFields.sanitizePackageName` or `ID_PATTERN_TEXT` does not exist (plan 007 did
  not land), stop and report — do not define your own copy.

## Git workflow

Commit in the worktree:
`fix(wizard): validate live fields, wire server URL, repair sync, EDT-safe errors (plan 006)`

# Plan 003: Build the New Project wizard UI backed by live Initializr metadata

> **Executor instructions**: Follow this plan step by step. Run every
> verification command and confirm the expected result before moving to the
> next step. If anything in the "STOP conditions" section occurs, stop and
> report — do not improvise. When done, update the status row for this plan
> in `plans/README.md` — unless a reviewer dispatched you and told you they
> maintain the index.

## Status

- **Priority**: P1
- **Effort**: L
- **Risk**: MED
- **Depends on**: plans/001-scaffold-baseline.md, plans/002-api-client.md
- **Category**: feature
- **Planned at**: commit after plan 002 lands (`feat: initializr api client`)

## Why this matters

This is the visible product: the wizard users see under File ▸ New Project.
It must mirror the native Ultimate experience — settings form first,
dependency picker second — but render from live server metadata so it never
goes stale. This plan wires `SpringInitializrModuleBuilder` (placeholder from
plan 001) to real steps using `InitializrClient` from plan 002.

## Current state

After plans 001–002:

- `io.springinitio.initializr.SpringInitializrModuleBuilder` exists with a stub
  `setupRootModel` and static name/description. It is registered in
  `plugin.xml` via `<moduleBuilder builderClass="..."/>`.
- `io.springinitio.initializr.client.InitializrClient` offers
  `fetchMetadata(): InitializrMetadata` and
  `generate(GenerationRequest): ByteArray`. Models:
  `ValueHintBlock/ValueHint`, `DependencyGroup/DependencyDescriptor`,
  `GenerationRequest`.
- Build commands: `./gradlew build|test|verifyPlugin`.

Platform facts the executor needs (inlined):

- Wizard steps come from overriding in `ModuleBuilder`:
  - `getCustomOptionsStep(WizardContext, ModuleBuilder)` → return a
    `ModuleWizardStep` shown FIRST (project-level fields).
  - `createWizardSteps(WizardContext, ModulesProvider)` → array of further
    steps (dependency picker).
- A `ModuleWizardStep` implements:
  - `getComponent(): JComponent` (Swing UI)
  - `updateDataModel()` (called on Next/Finish)
  - `validate(): Boolean` and optional `getPreferredFocusedComponent()`
- Long-running work must run off the EDT: use
  `ProgressManager.getInstance().runProcessWithProgressSynchronously { }` or
  `ApplicationManager.getApplication().executeOnPooledThread` + invokeLater.
  NEVER call `InitializrClient.fetchMetadata()` directly inside
  `getComponent()` on the EDT.
- UI construction uses IntelliJ's UI DSL:
  `com.intellij.util.ui.FormBuilder` or Kotlin UI DSL
  (`panel { row("Label:") { ... } }`) — both available in IC.

## Commands you will need

| Purpose | Command | Expected on success |
|---|---|---|
| Build | `./gradlew build` | exit 0 |
| Tests | `./gradlew test` | all pass |
| Manual smoke | `./gradlew runIde` | IDE sandbox opens; File ▸ New Project shows "Spring Initializr Wizard" entry |

Manual smoke is part of done criteria for this plan only (UI cannot be
asserted headlessly). The dispatching reviewer may perform it or accept a
screenshot pasted into the agent's final report.

## Scope

**In scope** (the only files you should modify/create):
- `src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt`
  (replace stub)
- `src/main/kotlin/io/springinitio/initializr/ui/SettingsStep.kt` (create)
- `src/main/kotlin/io/springinitio/initializr/ui/DependenciesStep.kt` (create)
- `src/main/kotlin/io/springinitio/initializr/ui/WizardState.kt` (create)
- `src/main/resources/icons/springIcon.svg` (create — simple green leaf square,
  16x16; any valid SVG placeholder is acceptable)

**Out of scope** (do NOT touch):
- Anything under `client/` — its API is frozen by plan 002's tests.
- Project generation/import after Finish (zip download) — plan 004.
- `plugin.xml` extension registration — already correct from plan 001.
- Settings/preferences page (deferred beyond v1).

## Git workflow

- Branch: `advisor/003-wizard-ui` off latest `main`.
- Conventional commits per step.
- Do NOT push or open a PR.

## Steps

### Step 1: WizardState

A plain mutable holder shared between steps (stored as a field on the builder):

```kotlin
package io.springinitio.initializr.ui

import io.springinitio.initializr.client.DependencyGroup
import io.springinitio.initializr.client.InitializrMetadata

class WizardState {
    var metadata: InitializrMetadata? = null
    var groups: List<DependencyGroup> = emptyList()
    val selectedDependencies = LinkedHashSet<String>()

    // Settings fields
    var type: String = "maven-project"
    var language: String = "java"
    var bootVersion: String = ""
    var packaging: String = "jar"
    var javaVersion: String = "17"
    var groupId: String = ""
    var artifactId: String = ""
    var name: String = ""
    var description: String = ""
    var packageName: String = ""
}
```

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 2: SettingsStep

`ModuleWizardStep` containing, top-to-bottom (FormBuilder layout):

- Server base URL field (default `https://start.spring.io`)
- Combo boxes populated from metadata blocks: `type` (hardcode options
  maven-project / gradle-project / gradle-kotlin-dsl), language, bootVersion,
  javaVersion, packaging
- Text fields: groupId, artifactId, name, description, packageName
- ArtifactId/name/packageName auto-sync: editing artifactId updates name and
  packageName (`groupId.artifactId`) when the user hasn't manually edited them

Loading strategy: constructor receives a preloaded `InitializrMetadata`.
The module builder loads metadata BEFORE showing steps (see Step 4) with a
synchronous progress dialog ("Contacting Spring Initializr server…"). On
failure show an error dialog listing the message and let the user cancel;
never throw raw exceptions into the wizard.

Validation (`validate()`): all of groupId/artifactId/name/packageName match
`[a-zA-Z0-9._-]+`; description non-blank; bootVersion selected. Show inline
error text via a status label rather than modal popups where possible.

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 3: DependenciesStep

`ModuleWizardStep` with:

- A filter text field at top (live filtering on keystroke)
- A scrollable list of collapsible group sections (one per
  `DependencyGroup`); each dependency row has a checkbox + name +
  description tooltip
- Selection count label at bottom ("3 dependencies selected")
- Filtering matches name/description case-insensitively and auto-expands
  matching groups

Selection writes to `state.selectedDependencies` in `updateDataModel()`.

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 4: Wire the builder

Rewrite `SpringInitializrModuleBuilder`:

```kotlin
class SpringInitializrModuleBuilder : ModuleBuilder() {
    private val state = WizardState()
    private var loadedMetadata: InitializrMetadata? = null

    override fun getPresentableName() = "Spring Initializr Wizard"
    override fun getNodeIcon() = IconLoader.getIcon("/icons/springIcon.svg", javaClass)

    override fun getCustomOptionsStep(context: WizardContext, provider: ModulesProvider): ModuleWizardStep {
        if (loadedMetadata == null) {
            ProgressManager.getInstance().runProcessWithProgressSynchronously {
                loadedMetadata = try {
                    InitializrClient().fetchMetadata()
                } catch (e: Exception) {
                    null
                }
            }
        }
        // If load failed, Steps must degrade gracefully: SettingsStep shows
        // an error banner and disables Finish until user retries or cancels.
        return SettingsStep(state, loadedMetadata)
    }

    override fun createWizardSteps(
        context: WizardContext,
        modulesProvider: ModulesProvider
    ): Array<ModuleWizardStep> =
        arrayOf(DependenciesStep(state))
}
```

Keep `setupRootModel` minimal — generation replaces it in plan 004; leave it
compiling exactly as-is otherwise.

**Verify**: `./gradlew build` → exit 0; then manual smoke below.

### Step 5: Manual smoke

`./gradlew runIde`. In the sandbox IDE: File ▸ New Project ▸ left pane shows
"Spring Initializr Wizard" with icon; selecting it shows the settings form
populated with live defaults from start.spring.io; Next shows grouped
dependencies; search filters them. Cancel and close the sandbox.

**Verify**: screenshot or written confirmation in agent report.

## Test plan

Headless unit tests are limited for Swing, but add one pure test:

- `src/test/kotlin/io/springinitio/initializr/ui/FieldValidationTest.kt`:
  extract validation regexes/logic into a package-private object
  (`ProjectFields.isValidGroupId(...)` etc.) and test valid/invalid cases
  (empty, spaces, unicode, dots, hyphens).

Verification: `./gradlew test` → all pass including ≥6 new assertions.

## Done criteria

Machine-checkable. ALL must hold:

- [ ] `./gradlew build` exits 0
- [ ] `./gradlew test` exits 0 including new FieldValidationTest
- [ ] `grep -c 'com.intellij' src/main/kotlin/io/springinitio/initializr/ui/*.kt src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt` returns counts > 0 (platform integration present) while `client/` stays platform-free
- [ ] `test -f src/main/resources/icons/springIcon.svg` succeeds
- [ ] Manual smoke performed (or explicitly reported blocked with reason)
- [ ] No files outside the in-scope list modified (`git status`)
- [ ] `plans/README.md` status row updated

## STOP conditions

Stop and report back (do not improvise) if:

- `getCustomOptionsStep`/`createWizardSteps` signatures do not resolve on the
  2024.2 SDK — API drift; report exact compiler errors, do not switch to a
  different wizard EP without instruction.
- Metadata loading makes the wizard hang >10s consistently against
  start.spring.io — report; caching design may need to move earlier.
- A verification fails twice after a reasonable fix attempt.

## Maintenance notes

- Plan 004 will replace `setupRootModel` and consume
  `state.toGenerationRequest()` — keep `WizardState` public API stable.
- Reviewer focus: no network calls on EDT; no blocking dialogs outside
  progress wrappers; validation errors inline, not modal.

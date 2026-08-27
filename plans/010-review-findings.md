# Plan 010 — Fix the four surviving review findings

Role: backend-dev · Tier: sonnet · Deps: none

## Context (recon — do not rediscover)

- IntelliJ Platform plugin, Kotlin, Gradle KTS, JVM 17. `sinceBuild = 241` (IntelliJ 2024.1).
- Build: `./gradlew compileKotlin test buildPlugin`.
- Files you own:
  - `src/main/kotlin/io/springinitio/initializr/ui/SettingsStep.kt`
  - `src/main/kotlin/io/springinitio/initializr/ui/ProjectFields.kt`
  - `src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt`
  - a NEW file `src/main/kotlin/io/springinitio/initializr/settings/InitializrSettings.kt`
  - `src/test/kotlin/io/springinitio/initializr/ui/FieldValidationTest.kt` (extend only)
- Files you must NOT touch: `DependenciesStep.kt` (a sibling plan is rewriting it),
  `WizardState.kt`, `InitializrClient.kt`, `InitializrModels.kt`, `ProjectGenerator.kt`,
  `README.md`, `plugin.xml`.

---

## FINDING 1 — multi-line errors render as one run-on line

`SettingsStep.validate()` does:

```kotlin
val message = errors.joinToString("\n")
statusLabel.text = message
throw ConfigurationException(message)
```

`statusLabel` is a `JBLabel`. Swing labels do not render `\n`, so with several errors the
inline hint collapses into an unreadable run-on line. (The `ConfigurationException` dialog
is fine — this is only the inline label.)

**Fix**: keep the plain-text `\n` message for the exception, and give the label its own
HTML build:

```kotlin
val message = errors.joinToString("\n")
statusLabel.text = errors.joinToString(
    separator = "<br>", prefix = "<html>", postfix = "</html>"
) { com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(it) }
throw ConfigurationException(message)
```

Escaping matters: the messages embed `ProjectFields.ID_PATTERN_TEXT`, and the label would
otherwise try to parse stray markup. On the success path keep `statusLabel.text = ""`.

Do the same HTML treatment for the reload-failure message set in `wireReload()` — the
server's error text is untrusted and must be escaped before landing in an HTML label.

---

## FINDING 2 — `recomputeDerivedFields()` does not consult the `syncing` guard

Behaviour is currently correct only because every programmatic write happens to be wrapped
in `setProgrammatically`. That is an invariant nothing enforces, and the group-id listener
already re-enters this function during `applyMetadataDefaults()`.

**Fix**: make the guard explicit — first line of `recomputeDerivedFields()`:

```kotlin
private fun recomputeDerivedFields() {
    if (syncing) return
    ...
}
```

**IMPORTANT — verify the ordering consequence before you commit.** `applyMetadataDefaults()`
writes `groupIdField` and `artifactIdField` via `setProgrammatically`, and with this guard
those writes will NO LONGER trigger derivation. That is the correct behaviour *only if*
`applyMetadataDefaults()` also explicitly seeds `nameField` and `packageNameField`.

It seeds them from `md.name?.default` and `md.packageName?.default`, which can be null. So
after `applyMetadataDefaults()`, add an explicit derivation for the fields the server did
not supply:

```kotlin
if (md.name?.default == null) setProgrammatically(nameField, artifactIdField.text)
if (md.packageName?.default == null) {
    val g = groupIdField.text.trim()
    val a = artifactIdField.text.trim()
    setProgrammatically(
        packageNameField,
        ProjectFields.sanitizePackageName(if (g.isNotEmpty()) "$g.$a" else a)
    )
}
```

Place this at the END of `applyMetadataDefaults()`, after all the other seeding.

---

## FINDING 3 — `ID_PATTERN` and `ID_PATTERN_TEXT` duplicate the same literal

`ProjectFields.kt` currently declares both independently; they can drift.

**Fix**: derive one from the other.

```kotlin
const val ID_PATTERN_TEXT = "[a-zA-Z0-9._-]+"
private val ID_PATTERN = Regex(ID_PATTERN_TEXT)
```

Declaration order matters in a Kotlin `object` — `const val` must come first. Change nothing
else in this file; every existing behaviour and signature stays identical. All 10 existing
`FieldValidationTest` tests must still pass untouched.

---

## FINDING 4 — the initial metadata fetch always hits the default server

`SpringInitializrModuleBuilder.getCustomOptionsStep()` builds `InitializrClient()` with the
hard-coded default. A user with a corporate/air-gapped Initializr must press **Reload**
every single time they open the wizard, because the wizard does not remember their server.

**Fix**: persist the last-used server URL at application level and seed the initial fetch
from it.

### 4a. New file `src/main/kotlin/io/springinitio/initializr/settings/InitializrSettings.kt`

```kotlin
package io.springinitio.initializr.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(name = "SpringInitializrWizardSettings", storages = [Storage("springInitializrWizard.xml")])
class InitializrSettings : PersistentStateComponent<InitializrSettings.State> {

    data class State(var serverUrl: String = DEFAULT_SERVER_URL)

    private var state = State()

    override fun getState(): State = state
    override fun loadState(state: State) { this.state = state }

    var serverUrl: String
        get() = state.serverUrl.ifBlank { DEFAULT_SERVER_URL }
        set(value) { state.serverUrl = value.trim().removeSuffix("/").ifBlank { DEFAULT_SERVER_URL } }

    companion object {
        const val DEFAULT_SERVER_URL = "https://start.spring.io"
        fun getInstance(): InitializrSettings =
            ApplicationManager.getApplication().getService(InitializrSettings::class.java)
    }
}
```

`@Service` registers itself — do NOT add anything to `plugin.xml`.

Note the nested class is named `State` and the annotation is also `@State`. Reference the
annotation as `com.intellij.openapi.components.State` in the import and the nested data
class as `InitializrSettings.State` in the `PersistentStateComponent` type argument, exactly
as written above. If that collides, rename the nested class to `SettingsState` and adjust —
but keep the persisted `name = "SpringInitializrWizardSettings"` unchanged.

### 4b. `SpringInitializrModuleBuilder.getCustomOptionsStep()`

Build the initial client from the remembered URL:

```kotlin
val savedUrl = InitializrSettings.getInstance().serverUrl
...
result[0] = InitializrClient(savedUrl).fetchMetadata()
```

Pass `savedUrl` into the `SettingsStep` constructor as a new third parameter
`initialServerUrl: String`, so the field shows the remembered value rather than the
hard-coded default.

Also update the error dialog text to name the URL that actually failed:
`"Could not load metadata from $savedUrl. Check your network connection or press Reload in the wizard after correcting the URL."`

### 4c. `SettingsStep`

- Add the constructor parameter `initialServerUrl: String = InitializrSettings.DEFAULT_SERVER_URL`
  and initialise `serverUrlField` with it instead of the hard-coded literal.
- In `updateDataModel()`, after computing `state.serverUrl`, persist it:
  `InitializrSettings.getInstance().serverUrl = state.serverUrl`
- In the Reload success branch, persist it too, so a successful reload is remembered even
  if the user later cancels the wizard.

### 4d. Test

`InitializrSettings` needs the platform to be instantiated as a service, so do NOT write a
test that calls `getInstance()`. Instead add a plain unit test for the normalisation logic
by testing the `State` data class + a `set` on a directly-constructed
`InitializrSettings()` instance (construction without the service registry is fine; only
`getInstance()` needs the platform). Assert:
- default is `https://start.spring.io`
- a trailing `/` is stripped
- blank input falls back to the default
- surrounding whitespace is trimmed

Put it in a new file `src/test/kotlin/io/springinitio/initializr/settings/InitializrSettingsTest.kt`.
If constructing `InitializrSettings()` outside the platform throws, drop this test, say so
explicitly in your report, and move on — do not fight the fixture.

---

## Done criteria (run all three; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
./gradlew buildPlugin -q
```

Then confirm by reading the final files:
- `ProjectFields.kt` declares the regex literal exactly once
- `recomputeDerivedFields()` starts with the `syncing` guard
- `statusLabel.text` is only ever assigned `""` or an `<html>`-wrapped string
- no `InitializrClient()` no-arg construction remains anywhere in `src/main`

## STOP conditions

- If `@Service(Service.Level.APP)` is unavailable at `sinceBuild = 241`, stop and report.
- If applying FINDING 2's guard makes any existing test fail, stop and report which — do not
  paper over it by removing the guard.

## Git workflow

Commit in the worktree:
`fix: escape+wrap inline errors, guard sync re-entry, dedupe pattern, remember server URL (plan 010)`

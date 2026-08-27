# Plan 012 — CRITICAL: the project is never generated

Role: backend-dev · Tier: sonnet · Deps: none

## Context (recon — do not rediscover)

- IntelliJ Platform plugin, Kotlin, Gradle KTS, JVM 17. `sinceBuild = 241`.
- Build: `./gradlew compileKotlin test buildPlugin` — currently green, 37 tests pass.
- Files you own:
  - `src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt`
  - `src/main/kotlin/io/springinitio/initializr/ui/SettingsStep.kt`
- Touch nothing else. Do NOT modify `ProjectGenerator.kt`, `InitializrClient.kt`,
  `DependenciesStep.kt`, `WizardState.kt`, or any test other than the one named below.

---

## THE BUG (user-confirmed: finishing the wizard yields only `.idea`, no project)

`SpringInitializrModuleBuilder.commitModule()` begins:

```kotlin
override fun commitModule(project: Project, model: ModifiableModuleModel?): Module? {
    val dir = targetDir ?: return super.commitModule(project, model)
    ...generate...
}
```

`targetDir` is assigned ONLY inside `setupRootModel()`:

```kotlin
override fun setupRootModel(model: ModifiableRootModel) {
    val contentEntry = doAddContentEntry(model)
    contentEntry?.file?.let { targetDir = java.io.File(it.path) }
}
```

But `setupRootModel()` is invoked BY the platform from inside `super.commitModule()`
(`ModuleBuilder.commitModule` -> `createAndCommitIfNeeded` -> `createModule` ->
`setupRootModel`). So at the moment our `commitModule` body starts, `targetDir` is always
`null` on a fresh wizard run. The elvis returns immediately, the generation block is never
reached, and no HTTP request is ever made. The user gets a bare module and `.idea` only.

There is no error path — the failure is completely silent. This is the top-priority fix.

## The fix — take the directory from `contentEntryPath`, and generate BEFORE the module is created

`ModuleBuilder.getContentEntryPath()` is populated by the wizard's project name/location
step (which runs before Finish), so it IS available when `commitModule` starts. Files must
land on disk BEFORE `super.commitModule()` runs, so that `setupRootModel`'s content entry
and the subsequent project import see a populated directory.

Rewrite `commitModule` as:

```kotlin
override fun commitModule(project: Project, model: ModifiableModuleModel?): Module? {
    val path = contentEntryPath?.takeIf { it.isNotBlank() }
    if (path == null) {
        Messages.showErrorDialog(
            project,
            "Could not determine the project directory; nothing was generated.",
            "Spring Initializr"
        )
        return super.commitModule(project, model)
    }

    val dir = java.io.File(path)
    val request = state.toGenerationRequest()
    val client = InitializrClient(state.serverUrl.ifBlank { DEFAULT_SERVER_URL })

    var failure: String? = null
    var skipped: List<String> = emptyList()

    val completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(
        {
            val indicator = ProgressManager.getInstance().progressIndicator
            try {
                if (!dir.exists() && !dir.mkdirs()) {
                    failure = "Could not create the project directory: $path"
                    return@runProcessWithProgressSynchronously
                }
                val result = ProjectGenerator(client).generate(request, dir.toPath(), indicator)
                skipped = result.skippedEntries
            } catch (e: InitializrException) {
                failure = e.message ?: "Unknown error during project generation"
            } catch (e: java.io.IOException) {
                failure = e.message ?: "Could not write the generated project to disk"
            }
        },
        "Generating Spring Boot Project…",
        true,
        project
    )

    if (!completed) throw RuntimeException("Project generation was cancelled")
    if (failure != null) {
        Messages.showErrorDialog(project, failure, "Project Generation Failed")
        throw RuntimeException(failure)
    }

    if (skipped.isNotEmpty()) {
        Logger.getInstance(SpringInitializrModuleBuilder::class.java)
            .warn("Skipped ${skipped.size} archive entries escaping target: $skipped")
    }

    // Synchronous refresh so the platform sees the files before the module is created.
    VfsUtil.markDirtyAndRefresh(false, true, true, dir)

    return super.commitModule(project, model)
}
```

Notes you must honour:
- **`markDirtyAndRefresh`'s first argument is `async`.** The current code passes `true`
  (async), which races module creation. It MUST be `false` here so the refresh completes
  before `super.commitModule()`.
- Do the refresh OUTSIDE the progress lambda (it was inside before).
- `Logger` import: `com.intellij.openapi.diagnostic.Logger`. Import it properly rather than
  using the fully-qualified inline form the old code used.
- Keep the cancellation check BEFORE the failure check, and keep both before the refresh.

### `setupRootModel`

`targetDir` is now unused. Delete the `private var targetDir` field entirely and simplify:

```kotlin
override fun setupRootModel(model: ModifiableRootModel) {
    doAddContentEntry(model)
}
```

### Shared default URL constant

Replace the two hard-coded `"https://start.spring.io"` literals in this file with
`InitializrSettings.DEFAULT_SERVER_URL` (already imported for the settings service) — or, if
that reads awkwardly at the call site, define `private const val DEFAULT_SERVER_URL` at file
scope and use it consistently. Do not leave the literal duplicated.

---

## SECOND FIX — the user has to retype the project name

After the dependency step, the wizard's standard name/location step opens with an empty or
default name, forcing the user to retype what they already entered as the Artifact ID.

**Fix**: seed `WizardContext.projectName` from the artifact id.

1. In `SpringInitializrModuleBuilder`, keep the context handed to `getCustomOptionsStep`:

```kotlin
private var wizardContext: WizardContext? = null

override fun getCustomOptionsStep(context: WizardContext, parentDisposable: Disposable): ModuleWizardStep {
    wizardContext = context
    ...
    return SettingsStep(state, loadedMetadata, savedUrl) { name ->
        if (name.isNotBlank()) context.projectName = name
    }
}
```

2. In `SettingsStep`, add a trailing constructor parameter:

```kotlin
private val onProjectNameChanged: (String) -> Unit = {}
```

   and call it at the END of `updateDataModel()`:

```kotlin
onProjectNameChanged(state.artifactId)
```

   `updateDataModel()` runs when the user leaves the settings step, which is before the
   name/location step is shown, so the field will be pre-filled.

3. This is best-effort UX. If `WizardContext.projectName` turns out to be read-only or the
   assignment does not compile at `sinceBuild = 241`, DROP this second fix entirely, report
   that you dropped it and why, and keep the critical generation fix. Do not let it block.

---

## Regression test — MANDATORY

The generation bug was a lifecycle-ordering defect, exactly like the two before it, and no
test could have caught it because `commitModule` needs the platform. What IS testable is the
guard that made it silent. Add to
`src/test/kotlin/io/springinitio/initializr/ui/WizardStateTest.kt` (extend the existing file,
do not create a new one):

- `toGenerationRequest()` still produces a form whose `dependencies` value is the
  comma-joined selection, for a state carrying 3 dependencies — proving the request the
  builder would send is well-formed.
- `serverUrl` blank in state still yields the default in the request path used by
  `commitModule` (assert `WizardState().serverUrl == "https://start.spring.io"`).

Keep all 37 existing tests passing.

---

## Done criteria (run all three; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
./gradlew buildPlugin -q
```

Then confirm by reading the final `SpringInitializrModuleBuilder.kt`:
- the string `targetDir` does not appear anywhere in the file
- `commitModule` reads `contentEntryPath`
- `markDirtyAndRefresh` is called with `false` as its first argument, outside the progress lambda
- generation happens BEFORE `super.commitModule(...)` is called

## STOP conditions

- If `contentEntryPath` is not accessible from a Kotlin subclass of `ModuleBuilder` at
  `sinceBuild = 241`, stop and report — do not substitute a different path source without
  saying so.
- If `buildPlugin` fails for a reason you cannot trace to your own edits, stop and report the
  exact error.

## Git workflow

Commit in the worktree:
`fix(gen): generate before module creation using contentEntryPath (plan 012)`

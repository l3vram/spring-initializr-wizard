# Plan 004: Generate, download, and import the project on wizard Finish

> **Executor instructions**: Follow this plan step by step. Run every
> verification command and confirm the expected result before moving to the
> next step. If anything in the "STOP conditions" section occurs, stop and
> report — do not improvise. When done, update the status row for this plan
> in `plans/README.md` — unless a reviewer dispatched you and told you they
> maintain the index.

## Status

- **Priority**: P1
- **Effort**: M
- **Risk**: MED
- **Depends on**: plans/002-api-client.md, plans/003-wizard-ui.md
- **Category**: feature
- **Planned at**: commit after plans 002–003 land

## Why this matters

After the user clicks Finish, the plugin must POST the form to
`/starter.zip`, unpack it into the chosen project directory, and hand the new
project to IntelliJ's importer so Maven/Gradle sync starts — the last step
that separates this from a demo. This mirrors native behavior: download with
progress + cancel support, then automatic import.

## Current state

- `InitializrClient.generate(GenerationRequest): ByteArray` exists (plan 002),
  platform-free and tested.
- `WizardState` (plan 003) holds all settings + selected dependencies;
  `SpringInitializrModuleBuilder.setupRootModel` is still the plan-001 stub.
- Verification baseline: `./gradlew build|test|verifyPlugin`.

Platform facts (inlined):

- `ModuleBuilder.commitModule(Project, ModifiableModuleModel)` runs after
  root setup; for "create then open" flows, the standard pattern is:
  - In `setupRootModel(model)`: create content entry pointing at the target dir
    (available via `moduleFile.parent` or the WizardContext
    `projectBuilder` path), do NOT generate files there yet.
  - Override `getProjectModel()`/use
    `WizardContext.getProjectFileDirectory()` as applicable; simplest robust
    route used by similar plugins: perform zip write+extract inside
    `commitModule` (EDT-safe wrapper around background task) before returning,
    so import picks everything up.
- Background work pattern:
  ```kotlin
  ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Generating Spring Boot project", true) {
      override fun run(indicator: ProgressIndicator) { /* indicator.checkCanceled() in loops */ }
      override fun onSuccess() { /* trigger import */ }
  })
  ```
  BUT `commitModule` must complete before IDE proceeds — use
  `runProcessWithProgressSynchronously` there instead, with cancel wired to
  client timeouts.
- Triggering import without hard dependency on Maven/Gradle plugins:
  `ExternalSystemUtil.refreshProjects(...)` requires external-system module
  depends; simpler universal approach that works in IC out of the box:
  `ProjectManager.getInstance().reloadProject(project)` after writing files is
  weak. The accepted v1 approach: add `<depends>org.jetbrains.idea.maven</depends>`
  ONLY when type==maven-project is detected at runtime? NO — conditional
  runtime depends are not possible. Decision (binding): declare
  `<depends>com.intellij.modules.java</depends>` only, and after extraction
  call `VfsUtil.markDirtyAndRefresh(true, true, true, rootDir)`; the IDE's
  auto-import notification ("Maven/Gradle build script found") handles linking,
  exactly like opening any folder with a pom.xml. Do not add Maven/Gradle
  plugin depends in v1.

## Commands you will need

| Purpose | Command | Expected on success |
|---|---|---|
| Build | `./gradlew build` | exit 0 |
| Tests | `./gradlew test` | all pass |
| Verify plugin | `./gradlew verifyPlugin` | exit 0 |
| Manual smoke | `./gradlew runIde` | generated project opens and imports |

## Scope

**In scope** (the only files you should modify/create):
- `src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt`
  (extend: real generation flow)
- `src/main/kotlin/io/springinitio/initializr/gen/ProjectGenerator.kt` (create)
- `src/main/kotlin/io/springinitio/initializr/ui/WizardState.kt`
  (add `fun toGenerationRequest(): GenerationRequest`)
- `src/test/kotlin/io/springinitio/initializr/gen/ProjectGeneratorTest.kt` (create)
- reuse fixture `src/test/resources/fixtures/starter.zip` from plan 002

**Out of scope** (do NOT touch):
- `client/` API surface (frozen).
- Steps/UI classes from plan 003 except the one-line addition to WizardState.
- Any Maven/Gradle-specific integration code.

## Git workflow

- Branch: `advisor/004-generation-flow`.
- Conventional commits per step.
- Do NOT push or open a PR.

## Steps

### Step 1: WizardState.toGenerationRequest()

Map fields into a client `GenerationRequest`. Guard: bootVersion/javaVersion
defaulting to metadata defaults if empty.

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 2: ProjectGenerator

```kotlin
package io.springinitio.initializr.gen

class ProjectGenerator(private val client: InitializrClient) {
    fun generate(request: GenerationRequest, targetDir: Path, indicator: ProgressIndicator?): Path {
        val bytes = client.generate(request)
        unzip(bytes, targetDir, indicator)   // ZipInputStream, sanitize entries
        return targetDir
    }
}
```

Unzip rules (security-critical):

- Reject entries whose resolved path escapes `targetDir`
  (`entry.name.contains("..")` check AND canonical-path containment check).
  Skip such entries and record a warning list returned alongside.
- `indicator?.checkCanceled()` per entry; update `indicator.text = entry.name`.
- Preserve executable bit for `mvnw`/`gradlew`:
  `FileSystems.getDefault().supportedFileAttributeViews().contains("posix")` →
  `Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwxr-xr-x"))`.

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 3: Wire into builder lifecycle

In `SpringInitializrModuleBuilder`:

- Track target directory from WizardContext during step construction.
- Implement generation in `commitModule` (or `setupRootModel`, whichever
  compiles cleanly against the SDK — prefer commitModule):
  synchronous progress wrapper calling `ProjectGenerator.generate`, then
  `VfsUtil.markDirtyAndRefresh(true, true, true, targetDir)`.
- On `InitializrException`: show `Messages.showErrorDialog(message, "Project Generation Failed")`,
  return false-equivalent / rethrow as `CommitStepException` per SDK contract.

**Verify**: `./gradlew build verifyPlugin` → both exit 0.

### Step 4: Generator tests

`ProjectGeneratorTest.kt` (pure JUnit, no IDE classes — pass a null indicator):

- Happy path: load fixture `starter.zip`, extract to JUnit `@TempDir`; assert
  `pom.xml` exists at root, source dirs present, `mvnw` has posix exec bits
  (assumeTrue posix supported).
- Path traversal: craft a malicious zip in-test containing entry
  `../../evil.txt`; assert it is skipped and `evil.txt` does NOT exist outside
  temp dirs; assert warning recorded.

Verification: `./gradlew test` → all pass including ≥2 new tests.

### Step 5: Manual smoke

`./gradlew runIde` ▸ New Project ▸ Spring Initializr Wizard ▸ pick Web
dependency ▸ Finish. Expected: progress dialog, project directory populated,
editor opens with auto-import banner for pom.xml.

**Verify**: screenshot/written confirmation in agent report.

## Test plan

Covered in Step 4 (extraction integrity, traversal security, exec bits) plus
existing suites staying green. Pattern: plain JUnit 5 + `@TempDir` like
plan 002's client tests.

## Done criteria

Machine-checkable. ALL must hold:

- [ ] `./gradlew build test verifyPlugin` exits 0 end-to-end
- [ ] Traversal test passes (grep `evil` in test output shows skip assertion passing)
- [ ] Manual smoke performed or explicitly reported blocked
- [ ] No files outside the in-scope list modified (`git status`)
- [ ] `plans/README.md` status row updated

## STOP conditions

Stop and report back (do not improvise) if:

- `commitModule` signature/contract differs from the description above on the
  2024.2 SDK — report compiler/runtime errors verbatim instead of inventing an
  alternative lifecycle hook.
- Extraction cannot preserve exec bits portably on macOS/Linux CI — report;
  do NOT shell out to `chmod` from Java.
- A verification fails twice after a reasonable fix attempt.

## Maintenance notes

- If custom-instance Settings UI lands later, ProjectGenerator already takes
  any `InitializrClient` — no changes needed here.
- Reviewer focus: zip-slip containment logic (canonical path check), cancel
  propagation through indicator→client timeouts, EDT discipline.

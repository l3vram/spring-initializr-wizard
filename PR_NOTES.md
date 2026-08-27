# Pull Request: Add Spring Initializr New Project wizard (Community-compatible)

## Summary

This PR adds the **Spring Initializr Wizard** plugin (`io.springinitio.initializr`)
to the repository. It contributes a **File ▸ New Project** wizard that calls the
public Spring Initializr REST API to scaffold a Spring Boot project directly
inside the IDE. Unlike the Ultimate-only Spring Boot support, this plugin is built
on the IntelliJ **Platform** APIs and is verified against **IntelliJ IDEA
Community (IC)**, so it works in IDEA Community and every other IntelliJ-based
IDE — not only Ultimate.

## What's included

- **`001-scaffold-baseline`** — Gradle IntelliJ Plugin scaffold, `plugin.xml`,
  package `io.springinitio.initializr`, module structure, README, and CI
  baseline.
- **`002-api-client`** — `InitializrClient` REST client with live metadata
  fetch (dependencies/versions/languages/build tools/Java versions) and project
  archive download, backed by `OkHttp` + `kotlinx.serialization`.
- **`003-wizard-ui`** — `ProjectWizardStep` UI: server URL config, project
  metadata form, dependency search grouped by category, async metadata loading.
- **`004-generation-flow`** — `ProjectGenerator`: async download with progress
  and cancel, zip-slip-safe extraction, project import/auto-open; Maven/Gradle
  (Groovy + Kotlin DSL) output.
- **`005-ci-release`** — `build.yml` (`./gradlew build test verifyPlugin`) and
  `release.yml` (tag-triggered Marketplace publish) with automated
  Changelog-derived versioning.

## Verification

- `./gradlew build test verifyPlugin` — all green.
- Compatible builds verified on **IC 2024.2 / 2024.3 / 2025.1 / 2025.2**.
- **15 unit tests** covering client, metadata parsing, generator, and
  wizard-state logic.

## Publishing checklist (human action items)

1. Create the plugin listing on <https://plugins.jetbrains.com>.
2. Generate a **PUBLISH_TOKEN** from the Marketplace vendor account.
3. Obtain code-signing certificates (JetBrains Marketplace signing).
4. Add three GitHub repository **secrets** (values are yours — never committed):
   - `PUBLISH_TOKEN`
   - `CERTIFICATE_CHAIN`
   - `PRIVATE_KEY`
5. Publish: `git tag v0.1.0 && git push --tags` — this triggers `release.yml`.

## Bug-fix run (plans 006-013)

After release of v0.1.0, user testing and code review uncovered three critical
wizard-lifecycle defects and nine additional bugs. This run fixes all twelve.

### Critical bugs (lifecycle ordering)

1. **Validation deadlock** — `SettingsStep.validate()` read `state.*` fields
   before `updateDataModel()` populated them, causing all five validation errors
   to fire at once, blocking all input. Fixed by reading Swing components
   directly instead of state.

2. **Generation never ran** — `commitModule()` assigned to `targetDir` only
   inside `super.commitModule()`, then immediately checked it. Elvis operator
   always short-circuited; users got a bare module with no sources or error
   message. Fixed by taking directory from `contentEntryPath` and generating
   before the `super` call.

3. **Dependency picker permanently empty** — the list built once, lazily, in
   `getComponent()` before metadata arrived, then latched. Reported by users as
   "filter doesn't work". Fixed by rebuilding the list on every `updateStep()`
   and removing the latch.

### Other fixes

- **URL field dead**: `InitializrClient` always constructed with default; now
  wired with Reload button and persistence via new `InitializrSettings` service.
- **Auto-sync broken**: artifact-to-name/package sync never worked; `syncing`
  guard added.
- **GroupId listener missing**: package-name re-derivation now triggered on
  group ID change.
- **EDT violation**: `showErrorDialog` called from background thread; moved to
  EDT.
- **Package validation**: accepts illegal names (`my-app`, `com..example`,
  `com.class.demo`); now validates real Java rules + reserved words. Added
  `sanitizePackageName`.
- **Version field**: in metadata but never sent; now a UI field in form.
- **Missing Accept header** on `/metadata/client`; added `Accept: application/json`.
- **Multi-line validation errors** rendered as run-on in JBLabel; now
  HTML-wrapped and XML-escaped.
- **Hardcoded colors**: `Color.RED` replaced with theme-aware `JBColor.RED`.
- **Dialog layout**: padding added to both wizard steps.

### Dependency picker rewrite

Replaced collapsible checkbox sections with a `OnePixelSplitter` layout:
left panel shows `SearchTextField` + two-line results (name, description/group);
right panel shows "Selected dependencies" with click-to-remove. Filtering
matches name, description, and group; requires all whitespace-separated terms;
case-insensitive. Keyboard support: Down/Up navigate without leaving search
field, Enter toggles, already-selected items marked with check and never
reorder.

### Test coverage

Added 21 new tests (38 total):
- `WizardStateTest` (7 tests)
- `DependencyFilterTest` (10 tests)
- `InitializrSettingsTest` (4 tests)
- Package-name and sanitization cases in `FieldValidationTest`

Verification: `./gradlew compileKotlin test buildPlugin` passes all 38 tests,
0 failures.

### Known gap

All three critical bugs are wizard-lifecycle ordering defects that structurally
cannot be caught by unit tests — they require the IntelliJ platform test
fixture. Recommended next investment: a `HeavyPlatformTestCase` integration
test that instantiates the ModuleBuilder and walks the full wizard flow.

## Legal

This plugin is **not affiliated with, endorsed by, or sponsored by VMware
Tanzu / Broadcom** or the Spring project. It consumes the public Spring
Initializr REST API (`https://start.spring.io`) solely as a client.

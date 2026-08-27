# Decision Summary

Concise record of key architecture and compatibility decisions for the
Spring Initializr Wizard plugin (`io.springinitio.initializr`), v0.1.0.

## (a) Client-only architecture (over embedding initializr-web)

We chose to call the **public Spring Initializr REST API** from a thin client
(`InitializrClient`) rather than embedding/running the `initializr-web`
service inside the IDE.

- **Why**: embedding a Spring Boot service bundles a server, JVM lifecycle, and
  heavyweight deps into the plugin; it bloats the distribution and complicates
  signing/approval. A client reuses the host IDE's networking (OkHttp via the
  IntelliJ Platform) and stays light, sandboxed, and Marketplace-friendly.
- **Trade-off accepted**: depends on a reachable Initializr server; server URL
  is user-configurable with `https://start.spring.io` default.

## (b) Package and plugin IDs chosen

- Plugin id: `io.springinitio.initializr`
- Base package: `io.springinitio.initializr`
- Rationale: short, reverse-DNS, clearly namespaced; avoids collision with
  official `io.spring.*` ids so the plugin is not mistaken for a first-party
  VMware/Broadcom artifact.

## (c) `recommended()` verifier replaced with explicit IDE list

The `since-build`/`until-build` `recommended()` helper assumes a known latest
release. Because **IC 2025.3 does not exist** yet, `recommended()` produced an
invalid/over-eager range. We replaced it with an **explicit since-build list**
pinned to verified platforms: **IC 2024.2, 2024.3, 2025.1, 2025.2**.

## (d) IC 2024.2.4 signature adaptations

On IC 2024.2.4 the `ProjectWizardStep` / `GeneratorNewProjectWizardBuilder`
APIs differ from newer builds:

- `getCustomOptionsStep(WizardContext, Disposable)` — adapted the parameter
  order/types to the 2024.2.4 signature so the step wires correctly into the
  New Project flow.
- `commitModule(Project, ModifiableModuleModel?)` — matched the nullable
  `ModifiableModuleModel?` overload (absent in later APIs) for module commit
  compatibility.

These are guarded so newer IC versions use their native signatures.

## (e) Zip-slip protection in ProjectGenerator

Archive extraction in `ProjectGenerator` validates every entry path against the
target directory and rejects entries resolving outside it (leading `/`, `..`
segments), preventing path traversal / zip-slip from a malicious or corrupted
Initializr response.

## (f) MVP scope — explicitly deferred

v0.1.0 is scoped to **New Project scaffolding only**. Deferred to later
releases:

- **Add Starters** (add dependencies to an existing project).
- **YAML completion** (Spring Boot `application.yml` property/metadata
  completion).

These were out of scope for a production-grade first Marketplace submission.

## (g) Wizard validation reads Swing components, not state

In v0.1.0, `SettingsStep.validate()` read `state.*` fields, but the IntelliJ
wizard calls `validate()` BEFORE `updateDataModel()` populates state. This
meant every field read as empty, firing all validation errors at once and
blocking input.

- **Why**: The IntelliJ wizard lifecycle is: build UI → `validate()` → user
  edits → `updateDataModel()` → next step. State is a write-only sink, not a
  read source for validation.
- **Decision**: `validate()` now reads field values directly from the Swing
  components (`JTextField.getText()`, etc.), bypassing state entirely.

## (h) Project generation before super.commitModule()

In v0.1.0, `SpringInitializrModuleBuilder.commitModule()` began with
`val dir = targetDir ?: return super.commitModule()`, but `targetDir` was
assigned only inside `super.commitModule()`. The short-circuit always fired,
skipping generation entirely with no error shown to the user.

- **Why**: The platform invokes `setupRootModel()` from inside
  `super.commitModule()`, so `targetDir` does not exist beforehand.
- **Decision**: Take the directory from `contentEntryPath` (a constructor
  parameter, always available) and generate the project BEFORE calling
  `super.commitModule()`.
- **Synchronization change**: `VfsUtil.markDirtyAndRefresh` changed from async
  to synchronous so the platform sees the generated files before module
  creation begins.

## (i) Dependency picker rebuilt on updateStep()

In v0.1.0, `DependenciesStep.getComponent()` built the list once, lazily,
behind a `built` latch. The wizard calls `getComponent()` multiple times
during dialog assembly, before `state.metadata` exists — so the list latched
empty.

- **Why**: Lazy initialization with a latch is efficient for immutable lists,
  but the Initializr metadata is dynamic (fetched asynchronously in a previous
  step).
- **Decision**: Remove the latch. Rebuild the list in `updateStep()` when
  metadata is known to exist, and lazily in `getComponent()` only as a
  fallback.

## (j) Only verified server URLs persist via InitializrSettings

In v0.1.0, the server URL field was dead — `InitializrClient` was always
constructed with the hardcoded default. Users editing the URL field saw no
effect, and it reset on every IDE restart.

- **Why**: The URL was neither read from UI nor persisted. Persisting an
  unverified URL risks silently failing if the server is unreachable.
- **Decision**: Wire the URL field to the client. Add an `InitializrSettings`
  application service that persists only URLs that have successfully returned
  metadata (from the last successful metadata fetch). Include a Reload button
  to re-fetch and re-verify the URL. On fetch failure, the field is not
  persisted.

## (k) HeavyPlatformTestCase gap — integration test for wizard lifecycle

The three critical bugs (validation, generation, dependency picker) are all
wizard-lifecycle ordering defects. Unit tests cannot catch them because they do
not instantiate the IntelliJ platform wizard; they test isolated methods.

- **Why**: A real modular wizard test must instantiate `ModuleBuilder`,
  `ProjectWizardStep`, `WizardContext`, and the platform's dialog flow. This
  requires `HeavyPlatformTestCase`, which is not part of v0.1.0 scope.
- **Decision**: Record this as a known gap and prioritize a
  `HeavyPlatformTestCase` integration test in a future release. Such a test
  would step through the wizard UI programmatically, triggering lifecycle
  methods in the correct order, and verify that files are generated correctly.

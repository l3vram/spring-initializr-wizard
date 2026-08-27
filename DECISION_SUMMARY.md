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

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

## Legal

This plugin is **not affiliated with, endorsed by, or sponsored by VMware
Tanzu / Broadcom** or the Spring project. It consumes the public Spring
Initializr REST API (`https://start.spring.io`) solely as a client.

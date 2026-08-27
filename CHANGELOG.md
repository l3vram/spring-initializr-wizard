# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed

- **Wizard validation deadlock** — `SettingsStep.validate()` read wizard state before it was populated, causing all validation errors to fire simultaneously and blocking user input. Now reads Swing components directly.
- **Project generation never ran** — `commitModule()` read `targetDir` before it was assigned by the platform, so generation was silently skipped. Now takes directory from `contentEntryPath` and generates before `super.commitModule()`.
- **Dependency picker empty after fetch** — list rebuilt lazily before metadata arrived, then latched. Now rebuilds on `updateStep()` with live metadata.
- **Server URL field unused** — `InitializrClient` always constructed with default. Now wired with persistence via `InitializrSettings` and a Reload button.
- **Auto-sync broken** — `applyMetadataDefaults()` tripped "user edited" flags. Added `syncing` guard.
- **GroupId changes ignored** — no listener to re-derive package name. Added listener.
- **EDT violation in error handling** — `Messages.showErrorDialog()` called from background thread. Moved to EDT.
- **Package name validation too permissive** — accepted `my-app`, `com..example`, `com.class.demo`. Now validates Java package rules and reserved words; added `sanitizePackageName`.
- **Version field missing from form** — metadata contained `version` but UI and request omitted it. Now a UI field included in generation request.
- **Metadata endpoint missing Accept header** — added `Accept: application/vnd.initializr.v2.2+json`.
- **Multi-line validation errors rendered as run-on** — wrapped with HTML and XML escaping in JBLabel.
- **IDE theme colors ignored** — `Color.RED` hardcoded; replaced with `JBColor.RED`.
- **Dialog layout flush against frame** — added padding to both wizard steps.

### Added

- **Dependency picker UI redesign** — replaced collapsible sections with side-by-side `OnePixelSplitter`: search field and two-line results list (name, description/group) on left; selected dependencies with click-to-remove on right.
- **Dependency filter enhancements** — matches name, description, and group; requires all whitespace-separated terms; case-insensitive. Keyboard: Down/Up navigate search field, Enter toggles, already-chosen items marked with check.
- **Wizard state tests** — 7 tests covering state transitions and validation.
- **Dependency filter tests** — 10 tests covering search logic and matching.
- **InitializrSettings tests** — 4 tests for URL persistence across sessions.
- **Field validation tests** — package-name and sanitization coverage added.

### Changed

- `VfsUtil.markDirtyAndRefresh` changed from async to synchronous so platform sees generated files before module creation.

## [0.1.0] - 2026-08-27

Initial release — a File ▸ New Project wizard backed by the Spring Initializr
REST API, compatible with IntelliJ IDEA Community and all IntelliJ-based IDEs.

### Added

- **New Project wizard**: a `ProjectWizardStep` implementation adding a
  Spring Initializr entry under File ▸ New Project (works in Community, not
  just Ultimate).
- **Live metadata**: fetches dependencies, versions, languages, build tools, and
  Java versions from the configured Initializr server (defaults to
  `https://start.spring.io`) at runtime, no bundled snapshot.
- **Dependency search by category**: dependencies grouped by the server's
  `group` metadata with live filter-as-you-type search.
- **Maven / Gradle generation**: project generation with Maven, Gradle (Groovy
  DSL), and Gradle (Kotlin DSL) build scripts.
- **Async download**: archive download runs off the EDT with progress reporting
  and cancellation support.
- **Auto-import**: generated project is extracted and opened with the IDE's
  project importer wired in.
- **CI + release automation**: GitHub Actions `build.yml` (build/test/verify)
  and `release.yml` (tag-triggered publish) with Changelog-driven versioning.

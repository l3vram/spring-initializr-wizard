# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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

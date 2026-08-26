# Plan 005: CI pipeline, marketplace metadata, and release automation

> **Executor instructions**: Follow this plan step by step. Run every
> verification command and confirm the expected result before moving to the
> next step. If anything in the "STOP conditions" section occurs, stop and
> report — do not improvise. When done, update the status row for this plan
> in `plans/README.md` — unless a reviewer dispatched you and told you they
> maintain the index.

## Status

- **Priority**: P2
- **Effort**: M
- **Risk**: LOW
- **Depends on**: plans/001-scaffold-baseline.md (independent of 002–004 content)
- **Category**: dx / docs
- **Planned at**: commit from plan 001 baseline

## Why this matters

"Publish to the JetBrains Marketplace" requires: a signed zip built by CI,
`verifyPlugin` green across the compatibility range, complete plugin metadata
(description/screenshots/change-notes), and a publish token wired as a secret.
Automating this now means every later release is `git tag v0.1.0 && gh release`.
This plan also produces the README users see on the Marketplace listing.

## Current state

After plan 001 (this plan may run in parallel with 002–004):

- Gradle skeleton with `intellijPlatform { pluginVerifier(); zipSigner() }`
  already declared — signing tasks exist but need configuration inputs:
  `PUBLISH_TOKEN` and certificate chain env vars.
- Verification baseline: `./gradlew build|test|verifyPlugin`.
- README.md is a stub; LICENSE is Apache-2.0.

Marketplace facts (inlined):

- Publishing task from IntelliJ Platform Gradle Plugin 2.x:
  `./gradlew publishPlugin` with environment variable
  `PUBLISH_TOKEN` (token generated at plugins.jetbrains.com ▸ account ▸
  Tokens). Never hardcode it.
- Signing (required since 2023 for new plugins):
  `publishPlugin { certificateChain = ...; privateKey = ... }` fed from env
  vars `CERTIFICATE_CHAIN` / `PRIVATE_KEY`; the chain comes from a CA accepted
  by JetBrains (e.g., a free JetBrains-provided or self-managed cert).
- Plugin Verifier runs via `./gradlew verifyPlugin` against recommended IDEs;
  warnings about missing explicit `untilBuild` are acceptable when range is
  open-ended, errors are not.
- Marketplace listing needs: description ≥ short paragraph, change notes per
  version (`patchPluginXml.changeNotes`), icon 40x40 SVG/PNG at
  `src/main/resources/META-INF/pluginIcon.svg` (+13x13 `pluginIcon_13.svg`
  optional but recommended), screenshots optional at submission.
- Legal note (binding decision): product name avoids presenting itself as an
  official Broadcom/Spring product. Vendor string stays `spring-init-io`;
  description states "uses the public Spring Initializr API; not affiliated
  with VMware Tanzu/Broadcom".

## Commands you will need

| Purpose | Command | Expected on success |
|---|---|---|
| Build + tests | `./gradlew build` | exit 0 |
| Verify | `./gradlew verifyPlugin` | exit 0 |
| Build distributable | `./gradlew buildPlugin` | exit 0, zip in `build/distributions/` |
| Publish (needs secrets) | `./gradlew publishPlugin` | exit 0 — only run in CI |

## Scope

**In scope** (the only files you should modify/create):
- `.github/workflows/build.yml` (create)
- `.github/workflows/release.yml` (create)
- `.github/dependabot.yml` (create)
- `README.md` (replace stub)
- `CHANGELOG.md` (create)
- `src/main/resources/META-INF/pluginIcon.svg` (create — 40x40 leaf placeholder)
- `build.gradle.kts` (only: patchPluginXml changeNotes + publishPlugin config block reading env vars)

**Out of scope** (do NOT touch):
- All source code under `src/main/kotlin/` and `src/test/kotlin/`.
- `plugin.xml` identity fields (id/name/vendor stay as plan 001 set them).
- Running `publishPlugin` locally or creating real GitHub secrets.

## Git workflow

- Branch: `advisor/005-ci-release`.
- Conventional commits per step.
- Do NOT push or open a PR.

## Steps

### Step 1: build.yml

`.github/workflows/build.yml`:

```yaml
name: Build
on:
  push: { branches: [ main ] }
  pull_request:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '21' }
      - uses: gradle/actions/setup-gradle@v4
      - run: ./gradlew build verifyPlugin --stacktrace
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: plugin-artifacts
          path: build/reports/*
```

**Verify**: YAML parses: `python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/build.yml'))"` → exit 0 (install pyyaml if needed, else validate structurally).

### Step 2: release.yml

Triggers on tags `v*`. Jobs: same build steps, then
`./gradlew buildPlugin publishPlugin` with env
`PUBLISH_TOKEN: ${{ secrets.PUBLISH_TOKEN }}`,
`CERTIFICATE_CHAIN: ${{ secrets.CERTIFICATE_CHAIN }}`,
`PRIVATE_KEY: ${{ secrets.PRIVATE_KEY }}`, then create a GitHub Release with
the zip artifact via `softprops/action-gh-release@v2`.

**Verify**: YAML parses as above.

### Step 3: dependabot.yml

Gradle + github-actions ecosystems, weekly.

**Verify**: YAML parses.

### Step 4: Wire changeNotes + publish config in build.gradle.kts

```kotlin
intellijPlatform {
    pluginConfiguration {
        // existing ideaVersion block stays untouched
    }
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
    }
}
```

Add `<change-notes>` inside `plugin.xml`'s CDATA referencing CHANGELOG 0.1.0
(initial release summary) — or use `patchPluginXml { changeNotes = ... }`
reading a file; choose whichever compiles cleanly, do not duplicate sources of
truth.

**Verify**: `grep -n "PUBLISH_TOKEN" build.gradle.kts` → exactly one hit, sourced from env var only.

### Step 5: pluginIcon.svg

Create a valid 40x40 SVG (green rounded square with white leaf path). Any
clean placeholder passes; pixel perfection is deferred to pre-submission polish.

**Verify**: `python3 -c "import xml.dom.minidom; xml.dom.minidom.parse('src/main/resources/META-INF/pluginIcon.svg')"` → exit 0.

### Step 6: README + CHANGELOG

README sections (concise): what it is (screenshot slot), features list
matching plans 003–004 scope, install instructions, usage walkthrough,
configuration (server URL field), FAQ ("How is this different from Ultimate's
built-in wizard?" → works in Community), disclaimer line, license Apache-2.0,
development section (`./gradlew runIde`, `buildPlugin`, `verifyPlugin`),
acknowledgment linking spring-io/initializr.

CHANGELOG: Keep-a-Changelog format, `## [0.1.0] - unreleased` listing the
features delivered by plans 002–004.

**Verify**: `test -s README.md && test -s CHANGELOG.md` → exit 0.

### Step 7: Full gate

**Verify**: `./gradlew buildPlugin verifyPlugin` → exit 0; zip exists:
`ls build/distributions/*.zip` returns exactly one file.

## Test plan

No code tests added (config/docs only); gates are the workflow YAML parse
checks plus the full Gradle gate above.

## Done criteria

Machine-checkable. ALL must hold:

- [ ] `./gradlew buildPlugin verifyPlugin` exits 0
- [ ] Exactly one distributable zip exists in `build/distributions/`
- [ ] Both workflows + dependabot are valid YAML
- [ ] `grep -rn "secrets\." .github/workflows/` shows tokens only via `${{ secrets.* }}` — no literal values anywhere
- [ ] README contains the non-affiliation disclaimer line
- [ ] No files outside the in-scope list modified (`git status`)
- [ ] `plans/README.md` status row updated

## STOP conditions

Stop and report back (do not improvise) if:

- The `publishing { }` DSL shape differs on IntelliJ Platform Gradle Plugin
  2.6.0 — report exact DSL resolution errors; do not fall back to deprecated
  1.x `publishPlugin { }` syntax without instruction.
- Signing env var names conflict with what the plugin version expects — report
  the documented names found in the plugin's own source instead of guessing.
- A verification fails twice after a reasonable fix attempt.

## Maintenance notes

- Before the FIRST real publish, the human must: register the plugin ID on the
  Marketplace, generate PUBLISH_TOKEN, obtain signing certs, and add the three
  GitHub secrets. The workflow fails gracefully without them (publish step
  only runs on tag builds).
- Reviewer focus: no secret materialization in logs, tag filter correctness,
  artifact upload paths.

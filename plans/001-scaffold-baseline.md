# Plan 001: Scaffold the IntelliJ plugin skeleton with a running verification baseline

> **Executor instructions**: Follow this plan step by step. Run every
> verification command and confirm the expected result before moving to the
> next step. If anything in the "STOP conditions" section occurs, stop and
> report — do not improvise. When done, update the status row for this plan
> in `plans/README.md` — unless a reviewer dispatched you and told you they
> maintain the index.

## Status

- **Priority**: P1
- **Effort**: M
- **Risk**: LOW
- **Depends on**: none
- **Category**: tech-debt (greenfield baseline)
- **Planned at**: no commits yet (empty repository, greenfield)

## Why this matters

Every other plan in this run builds on a compiling, testable, verifiable plugin
skeleton. Without a baseline where `./gradlew build`, `./gradlew test`, and
`./gradlew verifyPlugin` all exit 0, later plans have no machine-checkable done
criteria. This plan establishes the repo, the Gradle + IntelliJ Platform setup,
a minimal-but-real extension contribution (a `ModuleBuilder` visible in the
New Project dialog), and one passing unit test.

## Current state

The working directory `/Volumes/ExtSSD/mac-storage/projects/spring-init-io`
contains only `.opencode/`. There is no git repository, no build files, no source.

Recon facts (apply everywhere):

- OS: macOS. Required toolchain: **JDK 17+** (21 preferred), Gradle via wrapper.
- Package root for ALL code in every plan: `io.springinitio.initializr`
  (`src/main/kotlin/io/springinitio/initializr/...`).
- Plugin identity used in `plugin.xml`: id `io.springinitio.initializr`,
  name `Spring Initializr Wizard`, vendor `spring-init-io`.
- Verification commands for every plan in this run:
  - Build + tests: `./gradlew build` → exit 0
  - Tests only: `./gradlew test` → exit 0
  - Plugin verifier: `./gradlew verifyPlugin` → exit 0, no errors
- Target platform: **IntelliJ IDEA Community 2024.2** as compile baseline;
  compatibility range `2024.1` to `261.*` (set via `sinceBuild`/`untilBuild`).
  The plugin must NOT depend on anything exclusive to IDEA Ultimate.
- HTTP stack decision (used by plan 002): `java.net.http.HttpClient` from the
  JDK plus **Gson**, which is already bundled inside the IDE platform — declare
  it as an IntelliJ bundled library, not a fat-jar dependency.
- License: Apache-2.0 (matches spring-io/initializr upstream).

## Commands you will need

| Purpose | Command | Expected on success |
|---|---|---|
| Init repo | `git init && git add -A && git commit -m "chore: initial plugin scaffold"` | exit 0 |
| Build + tests | `./gradlew build` | exit 0 |
| Tests only | `./gradlew test` | exit 0 |
| Verify plugin | `./gradlew verifyPlugin` | exit 0 |
| Clean sandbox check | `./gradlew runIde` | IDE starts (manual smoke; kill after confirming) |

First Gradle runs download ~500MB of IDE artifacts; that is expected, not a hang.
Use `--no-daemon` on CI-like constrained environments only.

## Scope

**In scope** (the only files you should modify/create):
- `.gitignore` (create)
- `LICENSE` (create — Apache-2.0 full text)
- `README.md` (create — stub: one paragraph, badges placeholder)
- `settings.gradle.kts` (create)
- `build.gradle.kts` (create)
- `gradle.properties` (create)
- `src/main/resources/META-INF/plugin.xml` (create)
- `src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt` (create)
- `src/main/kotlin/io/springinitio/initializr/ui/PlaceholderWizardStep.kt` (create)
- `src/test/kotlin/io/springinitio/initializr/SmokeTest.kt` (create)

**Out of scope** (do NOT touch):
- Any HTTP/API client code (plan 002 owns that).
- Any real wizard UI beyond the placeholder step (plans 003–004 own those).
- CI workflows, marketplace metadata, publishing config (plan 005 owns those).

## Git workflow

- Repo does not exist yet: `git init` first, default branch `main`.
- Commit style: conventional commits, e.g. `feat: register module builder extension`.
- Do NOT push or open a PR.

## Steps

### Step 1: Init repo and ignore files

Create `.gitignore` with the standard Gradle/Kotlin set:

```
.gradle/
build/
!gradle/wrapper/gradle-wrapper.jar
.idea/
*.iml
local.properties
.flow/
plans/.artifacts/
.DS_Store
```

Run `git init -b main`. Commit: `chore: init repository`.

**Verify**: `git rev-parse --is-inside-work-tree` → `true`

### Step 2: Gradle build files

`settings.gradle.kts`:

```kotlin
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

rootProject.name = "spring-initializr-wizard"
```

`gradle.properties`:

```
kotlin.code.style=official
org.gradle.jvmargs=-Xmx2g
platformVersion=2024.2.4
```

`build.gradle.kts` — IntelliJ Platform Gradle Plugin 2.x layout:

```kotlin
plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.1.20"
    id("org.jetbrains.intellij.platform") version "2.6.0"
}

group = "io.springinitio"
version = "0.1.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        create("IC", providers.gradleProperty("platformVersion").get())
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
        pluginVerifier()
        zipSigner()
    }
}

kotlin {
    jvmToolchain(17)
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
    pluginVerification {
        ides {
            recommended()
        }
    }
}

tasks {
    test {
        useJUnitPlatform()
    }
}
```

Note: `untilBuild = provider { null }` means "open-ended compatibility"; the
plugin verifier still gates real compatibility. If the verifier demands an
explicit upper bound, set `untilBuild = provider { "299.*" }` and note it.

**Verify**: `./gradlew help` → exit 0, prints `Welcome to Gradle` style help.

### Step 3: plugin.xml

`src/main/resources/META-INF/plugin.xml`:

```xml
<idea-plugin>
    <id>io.springinitio.initializr</id>
    <name>Spring Initializr Wizard</name>
    <vendor>spring-init-io</vendor>
    <description><![CDATA[
        Creates Spring Boot projects from any Spring Initializr server
        (https://start.spring.io by default) directly from the New Project
        wizard. Works in IntelliJ IDEA Community and all IntelliJ-based IDEs.
    ]]></description>

    <depends>com.intellij.modules.platform</depends>
    <depends>com.intellij.modules.java</depends>

    <extensions defaultExtensionNs="com.intellij">
        <moduleBuilder
            builderClass="io.springinitio.initializr.SpringInitializrModuleBuilder"/>
    </extensions>
</idea-plugin>
```

`com.intellij.modules.java` is present in Community Edition; requiring it is how
the native wizard-level integration stays available outside Ultimate.

**Verify**: file parses as XML: `python3 -c "import xml.dom.minidom,sys; xml.dom.minidom.parse('src/main/resources/META-INF/plugin.xml')"` → no output, exit 0.

### Step 4: Minimal ModuleBuilder

`src/main/kotlin/io/springinitio/initializr/SpringInitializrModuleBuilder.kt`:

```kotlin
package io.springinitio.initializr

import com.intellij.ide.util.projectWizard.ModuleBuilder
import com.intellij.openapi.module.ModuleType
import com.intellij.openapi.module.ModuleTypeManager
import com.intellij.openapi.roots.ModifiableRootModel

class SpringInitializrModuleBuilder : ModuleBuilder() {

    override fun getModuleType(): ModuleType<*> =
        ModuleTypeManager.getInstance().findByID("JAVA_MODULE")

    override fun getPresentableName(): String = "Spring Initializr Wizard"

    override fun getDescription(): String =
        "Generate a Spring Boot project using a Spring Initializr server."

    override fun setupRootModel(model: ModifiableRootModel) {
        // Placeholder until plan 004 wires real generation.
        val contentEntry = addContentEntry(model) ?: return
        model.addContentEntry(contentEntry.file!!)
    }
}
```

`src/main/kotlin/io/springinitio/initializr/ui/PlaceholderWizardStep.kt`: create
an empty file for now with only `package io.springinitio.initializr.ui` — plan 003
fills it. (This keeps the package directory in place without inventing API.)

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 5: Smoke test

JUnit 5 must be resolvable; add to `dependencies` in `build.gradle.kts`:

```kotlin
testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
testRuntimeOnly("org.junit.platform:junit-platform-launcher")
```

`src/test/kotlin/io/springinitio/initializr/SmokeTest.kt`:

```kotlin
package io.springinitio.initializr

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SmokeTest {
    @Test
    fun `sanity - math still works`() {
        assertEquals(4, 2 + 2)
    }
}
```

This test is intentionally trivial: its job is to prove the test harness runs,
not to test logic. Later plans replace/augment it.

**Verify**: `./gradlew test` → exit 0, report shows 1 passing test.

### Step 6: Full verification baseline + LICENSE + README

Add `LICENSE` (Apache-2.0 canonical text, copyright line
`Copyright 2026 spring-init-io contributors`) and a two-paragraph `README.md`
stub describing the plugin and pointing at start.spring.io.

Then run the complete baseline gate:

**Verify**: `./gradlew build verifyPlugin` → both tasks exit 0. The verifier
report (`build/reports/pluginVerifier`) lists IC 2024.2 as compatible with no
errors. Commit everything: `feat: plugin skeleton with verification baseline`.

## Test plan

- `SmokeTest` proves harness wiring (kept permanent as a canary).
- No behavior tests yet — nothing behavioral exists.

## Done criteria

Machine-checkable. ALL must hold:

- [ ] `git log --oneline` shows ≥2 commits on `main`
- [ ] `./gradlew build` exits 0
- [ ] `./gradlew test` exits 0 with ≥1 passing test
- [ ] `./gradlew verifyPlugin` exits 0
- [ ] `grep -q 'io.springinitio.initializr' src/main/resources/META-INF/plugin.xml` succeeds
- [ ] No files outside the in-scope list exist in `git status`
- [ ] `plans/README.md` status row updated to DONE

## STOP conditions

Stop and report back (do not improvise) if:

- The IntelliJ Platform Gradle Plugin 2.x cannot resolve `create("IC", ...)`
  after verifying network access — the DSL may have changed; report the exact
  Gradle error instead of switching plugins or downgrading to the deprecated
  `gradle-intellij-plugin` 1.x.
- `com.intellij.modules.java` fails to resolve as a dependency (it must exist in
  IC; its absence signals wrong platform type, not a reason to drop the depends).
- `./gradlew build` fails twice for the same error after a reasonable fix attempt.

## Maintenance notes

- Every future plan stamps its verification commands off this baseline; if the
  build script changes shape, update plans 002–005 expectations accordingly.
- Reviewer focus for this plan's PR: `sinceBuild="241"` open-ended range, and
  that NO Ultimate-only SDK classes were imported.

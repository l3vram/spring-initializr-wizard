# Plan 002: Implement the Initializr REST API client (pure Kotlin, platform-free)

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
- **Depends on**: plans/001-scaffold-baseline.md
- **Category**: feature
- **Planned at**: commit from plan 001 (`feat: plugin skeleton with verification baseline`)

## Why this matters

The wizard UI (plan 003) and the project generation flow (plan 004) both need a
typed client for the Spring Initializr HTTP API. Building it as **pure Kotlin
with zero IntelliJ Platform imports** means it is unit-testable without launching
an IDE sandbox — fast tests, no flakiness. This is exactly how the native client
works: it consumes `GET /metadata/client` for metadata and `POST /starter.zip`
for generation against any Initializr server.

## Current state

After plan 001 the repo has:

- Gradle + IntelliJ Platform Gradle Plugin 2.x skeleton; `./gradlew build`,
  `./gradlew test`, `./gradlew verifyPlugin` all exit 0.
- Package root: `io.springinitio.initializr`.
- Test harness: JUnit 5 via `useJUnitPlatform()`.
- Decision recorded in plan 001 recon: use JDK's `java.net.http.HttpClient` and
  **Gson** (bundled in the IDE platform). For this pure-Kotlin module we do NOT
  import Gson from the platform — declare it explicitly so plain JVM tests work:

Add to `build.gradle.kts` dependencies:

```kotlin
implementation("com.google.code.gson:gson:2.11.0")
```

### The upstream API contract (inlined facts — verified against spring-io/initializr docs)

Base URL default: `https://start.spring.io`

**Metadata endpoint** — `GET {base}/metadata/client`, JSON shape (abridged to
the fields this plugin consumes):

```json
{
  "bootVersion": {
    "type": "single-select", "default": "4.0.3",
    "values": [ {"id": "4.0.3", "name": "4.0.3"} ]
  },
  "packaging": {
    "type": "single-select", "default": "jar",
    "values": [ {"id": "jar", "name": "Jar"}, {"id": "war", "name": "War"} ]
  },
  "javaVersion": {
    "type": "single-select", "default": "21",
    "values": [ {"id": "17", "name": "17"}, {"id": "21", "name": "21"} ]
  },
  "language": {
    "type": "single-select", "default": "java",
    "values": [ {"id": "java"}, {"id": "kotlin"}, {"id": "groovy"} ]
  },
  "groupId": {"type": "text", "default": "com.example"},
  "artifactId": {"type": "text", "default": "demo"},
  "version": {"type": "text", "default": "0.0.1-SNAPSHOT"},
  "name": {"type": "text", "default": "demo"},
  "description": {"type": "text", "default": "Demo project for Spring Boot"},
  "packageName": {"type": "text", "default": "com.example.demo"},
  "dependencies": {
    "type": "hierarchical-multi-select",
    "values": [
      {
        "id": "web", "name": "Web",
        "values": [
          {"id": "web", "name": "Spring Web",
           "description": "Build web, including RESTful, applications using Spring MVC."}
        ]
      }
    ]
  }
}
```

Every select/text block follows `{ type, default, values[] }` where `values[]`
items are `{ id, name, description? }`. Parse with Gson into generic models —
do NOT hand-write one class per capability.

**Generation endpoint** — `POST {base}/starter.zip` with form parameters:

- `type`: e.g. `maven-project`, `gradle-project`, `gradle-kotlin-dsl` (list of
  valid ids comes from the full metadata under `"type"` in
  `metadata/client`; if absent in abridged responses, hardcode these three)
- `language`, `bootVersion`, `packaging`, `javaVersion`
- `groupId`, `artifactId`, `name`, `description`, `packageName`
- `dependencies`: comma-separated ids, e.g. `web,data-jpa`

Response: binary zip stream on HTTP 200. Errors come back as non-200 with a
JSON body containing a `message` field.

Server etiquette: send a descriptive `User-Agent` header
(`spring-initializr-wizard/<version>`); start.spring.io rate-limits unknown
agents.

## Commands you will need

| Purpose | Command | Expected on success |
|---|---|---|
| Build + tests | `./gradlew build` | exit 0 |
| Tests only | `./gradlew test` | exit 0 |
| One test class | `./gradlew test --tests "io.springinitio.initializr.client.*"` | all pass |
| Verify baseline intact | `./gradlew verifyPlugin` | exit 0 |

## Scope

**In scope** (the only files you should modify/create):
- `build.gradle.kts` (add gson dependency only)
- `src/main/kotlin/io/springinitio/initializr/client/InitializrModels.kt` (create)
- `src/main/kotlin/io/springinitio/initializr/client/InitializrClient.kt` (create)
- `src/main/kotlin/io/springinitio/initializr/client/InitializrException.kt` (create)
- `src/test/kotlin/io/springinitio/initializr/client/InitializrClientTest.kt` (create)
- `src/test/resources/fixtures/metadata-client.json` (create)
- `src/test/resources/fixtures/starter.zip` (create)

**Out of scope** (do NOT touch):
- Anything under `ui/`, the `ModuleBuilder`, or `plugin.xml` — plans 003–004.
- CI workflows / publishing config — plan 005.
- No settings UI for the base URL yet; the constructor takes it as a parameter.

## Git workflow

- Branch: `advisor/002-api-client` off `main`.
- Commits: conventional style, one per step.
- Do NOT push or open a PR.

## Steps

### Step 1: Models

`InitializrModels.kt` — Gson-mapped data classes:

```kotlin
package io.springinitio.initializr.client

data class InitializrMetadata(
    val bootVersion: ValueHintBlock?,
    val packaging: ValueHintBlock?,
    val javaVersion: ValueHintBlock?,
    val language: ValueHintBlock?,
    val groupId: TextDefault?,
    val artifactId: TextDefault?,
    val version: TextDefault?,
    val name: TextDefault?,
    val description: TextDefault?,
    val packageName: TextDefault?,
    val dependencies: DependencyGroups?
)

data class ValueHintBlock(val default: String?, val values: List<ValueHint>)
data class ValueHint(val id: String, val name: String?, val description: String?)
data class TextDefault(val default: String?)
data class DependencyGroups(val values: List<DependencyGroup>)
data class DependencyGroup(
    val id: String,
    val name: String,
    val values: List<DependencyDescriptor>
)
data class DependencyDescriptor(
    val id: String,
    val name: String,
    val description: String?
)

data class GenerationRequest(
    val type: String = "maven-project",
    val language: String = "java",
    val bootVersion: String,
    val packaging: String = "jar",
    val javaVersion: String,
    val groupId: String,
    val artifactId: String,
    val name: String,
    val description: String,
    val packageName: String,
    val dependencies: List<String>
) {
    fun toForm(): Map<String, String> = mapOf(
        "type" to type,
        "language" to language,
        "bootVersion" to bootVersion,
        "packaging" to packaging,
        "javaVersion" to javaVersion,
        "groupId" to groupId,
        "artifactId" to artifactId,
        "name" to name,
        "description" to description,
        "packageName" to packageName,
        "dependencies" to dependencies.joinToString(",")
    )
}
```

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 2: Exception type

`InitializrException.kt`: simple `RuntimeException` subclass carrying an optional
user-facing message extracted from an error body's `message` field.

**Verify**: compiles as part of next step's build.

### Step 3: Client

`InitializrClient.kt` requirements:

```kotlin
package io.springinitio.initializr.client

class InitializrClient(
    private val baseUrl: String = "https://start.spring.io",
    private val userAgent: String = "spring-initializr-wizard/0.1.0"
)
```

- `fun fetchMetadata(): InitializrMetadata` — GET `/metadata/client`, parse with
  Gson, wrap parse failures in `InitializrException`.
- `fun generate(request: GenerationRequest): ByteArray` — POST
  `/starter.zip`, `application/x-www-form-urlencoded` body built from
  `request.toForm()` with percent-encoding (use
  `java.net.URLEncoder.encode(v, StandardCharsets.UTF_8)`). Return raw bytes.
  On non-2xx: read the body, try to extract `"message"` via Gson, throw
  `InitializrException(message ?: "HTTP $code")`.
- Timeouts: connect 10s, request 120s (generation can be slow).
- Implementation must use only JDK + Gson imports. NO IntelliJ Platform classes.

**Verify**: `./gradlew compileKotlin` → exit 0.

### Step 4: Fixtures + tests

Create fixture files:

1. `src/test/resources/fixtures/metadata-client.json` — copy of a real
   response. Obtain it ONCE during development with:
   `curl -s https://start.spring.io/metadata/client -o src/test/resources/fixtures/metadata-client.json`
   (this is a dev-time artifact fetch, not a runtime dependency).
2. `src/test/resources/fixtures/starter.zip` — generate once with:
   `curl -s -d type=maven-project -d language=java -d bootVersion=4.0.0 -d groupId=demo -d artifactId=demo -d name=demo -d description=Demo -d packageName=com.example.demo -d packaging=jar -d javaVersion=17 -d dependencies=web https://start.spring.io/starter.zip -o src/test/resources/fixtures/starter.zip`
   If Boot 4.0.0 is rejected, substitute a version listed in the metadata fixture.

Tests in `InitializrClientTest.kt` (pure JUnit, no IDE):

- **Parsing happy path**: load `metadata-client.json` from resources, parse via
  Gson directly (or through a package-private `parseMetadata(String)` helper on
  the client), assert: bootVersion values non-empty, at least one dependency
  group named "Developer Tools"-like exists, defaults are non-null.
- **Form encoding**: `GenerationRequest(...).toForm()` produces
  `dependencies=web,data-jpa` for two deps and percent-encodes spaces in
  description.
- **Zip bytes round-trip**: feed `starter.zip` bytes through
  `java.util.zip.ZipInputStream`, assert entries include `pom.xml` (for
  maven-project fixture).
- **Error mapping**: point the client at a local `com.sun.net.httpserver.HttpServer`
  started in the test that returns 500 with `{"message":"boom"}`; assert
  `InitializrException` message == `"boom"`.

Do NOT write a live-network test against start.spring.io in the committed suite.

**Verify**: `./gradlew test --tests "io.springinitio.initializr.client.*"` → ≥4 passing.

## Test plan

Covered in Step 4: parse happy path, form encoding edge cases, zip integrity,
HTTP error mapping. Structural pattern: plain JUnit 5 like plan 001's SmokeTest.

Verification: `./gradlew test` → all pass including the new ones.

## Done criteria

Machine-checkable. ALL must hold:

- [ ] `./gradlew build` exits 0
- [ ] `./gradlew test` exits 0 with ≥5 total tests passing (smoke + new)
- [ ] `grep -rL 'intellij' src/main/kotlin/io/springinitio/initializr/client/` lists ALL client files (zero platform imports — check manually that no file under `client/` contains `com.intellij`)
- [ ] `test -f src/test/resources/fixtures/metadata-client.json && test -f src/test/resources/fixtures/starter.zip` succeeds
- [ ] No files outside the in-scope list modified (`git status`)
- [ ] `plans/README.md` status row updated

## STOP conditions

Stop and report back (do not improvise) if:

- start.spring.io is unreachable from the dev machine AND no cached fixture can
  be produced — report instead of fabricating fixture content.
- The live `/metadata/client` schema differs materially from the contract above
  (e.g. capabilities renamed) — report the actual schema diff before adapting.
- A step's verification fails twice after a reasonable fix attempt.

## Maintenance notes

- If custom-instance support is added later (Settings URL override), only the
  `baseUrl` constructor param changes consumers — keep the signature stable.
- Reviewer focus: no IntelliJ imports leaked into `client/`; timeouts present;
  error messages surfaced from server bodies rather than swallowed.

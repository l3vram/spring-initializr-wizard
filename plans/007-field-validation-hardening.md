# Plan 007 — Field validation hardening

Role: backend-dev · Tier: sonnet · Deps: none

## Context (recon — do not rediscover)

- Repo: IntelliJ Platform plugin, Kotlin, Gradle KTS. Build: `./gradlew compileKotlin test`.
- JVM toolchain 17. Tests: JUnit 5 (`useJUnitPlatform()`).
- Target file: `src/main/kotlin/io/springinitio/initializr/ui/ProjectFields.kt`
- Test file: `src/test/kotlin/io/springinitio/initializr/ui/FieldValidationTest.kt`

## Problem

`ProjectFields.isValidPackageName` reuses `ID_PATTERN = [a-zA-Z0-9._-]+`. That accepts
strings which are NOT legal Java package names:

- `my-app` (hyphen is illegal in a Java identifier)
- `com..example` (empty segment)
- `.com.example` / `com.example.` (leading/trailing dot)
- `com.1example` (segment starting with a digit)
- `com.class.demo` (Java reserved word as a segment)

Spring Initializr sanitizes server-side, so the user gets a package different from what the
wizard showed — silent surprise.

## Scope — ONLY this file plus its test

Do not touch `SettingsStep.kt`, `WizardState.kt`, or any other file. Another plan owns those.

## API contract — MUST be preserved exactly

These signatures are consumed by a sibling plan running in parallel. Keep them:

```kotlin
internal object ProjectFields {
    fun isValidGroupId(value: String): Boolean
    fun isValidArtifactId(value: String): Boolean
    fun isValidName(value: String): Boolean
    fun isValidPackageName(value: String): Boolean
    fun isValidDescription(value: String): Boolean
    fun isValidBootVersion(value: String): Boolean
}
```

## Steps

1. Keep `isValidGroupId`, `isValidArtifactId`, `isValidName`, `isValidDescription`,
   `isValidBootVersion` behaviourally unchanged (existing tests must still pass).

2. Rewrite `isValidPackageName` to validate a real Java package:
   - trim input; reject blank
   - split on `.`; reject if any segment is empty (covers leading/trailing/double dots)
   - each segment must match `[a-zA-Z_$][a-zA-Z0-9_$]*`
   - reject if any segment is a Java reserved word or a literal (`true`, `false`, `null`).
     Define the keyword set as a private `Set<String>` in the object.

3. Add `fun sanitizePackageName(value: String): String` — derives a legal package from a
   raw `groupId.artifactId` string: lowercase, replace every character that is not
   `[a-z0-9_]` or `.` with `_`, collapse repeated dots, strip leading/trailing dots, and
   prefix any segment starting with a digit or matching a keyword with `_`. Returns `""`
   for input that reduces to nothing. This is used by the sibling plan for auto-derivation.

4. Add `const val ID_PATTERN_TEXT = "[a-zA-Z0-9._-]+"` (public in the object) so error
   messages elsewhere can reference the pattern without duplicating the literal.

5. Extend `FieldValidationTest` with a `package name` group asserting:
   - accepted: `com.example.demo`, `com.example.my_app`, `a`, `com.example.demo2`
   - rejected: `""`, `"   "`, `my-app`, `com..example`, `.com.example`, `com.example.`,
     `com.1example`, `com.class.demo`, `com.example.demo!`
   - `sanitizePackageName("com.example.my-app") == "com.example.my_app"`
   - `sanitizePackageName("com.example.2fast") == "com.example._2fast"`
   - `sanitizePackageName("com..example.") == "com.example"`

## Done criteria (run these; all must pass)

```bash
./gradlew compileKotlin -q
./gradlew test -q
```

Every pre-existing test in `FieldValidationTest` must still pass unmodified except the
`package name follows id pattern` test, which you may rewrite as part of step 5.

## STOP conditions

- If `./gradlew test` fails for a reason unrelated to this file, stop and report.
- If preserving the API contract in §"API contract" is impossible, stop and report.

## Git workflow

Commit in the worktree: `fix(validation): enforce real Java package rules (plan 007)`

# Plan 008 — Translate README to Spanish

Role: docs · Tier: haiku · Deps: none

## Scope — ONLY `README.md`

Do not touch source code, `plugin.xml`, `CHANGELOG.md`, or any other file.

## Task

Rewrite `README.md` entirely in Spanish (neutral Latin American Spanish), replacing the
English content in place. Same file, same path.

## Rules

- Translate every section: title, intro, Features, Install, Usage, Configuration, FAQ,
  Disclaimer, License, Development, Acknowledgments.
- Translate the section HEADINGS too (`## Features` -> `## Caracteristicas`, etc. — use
  proper accents: `## Características`).
- DO NOT translate: shell commands, Gradle task names (`./gradlew runIde`), file paths,
  URLs, code blocks, product names (Spring Initializr, Spring Boot, IntelliJ IDEA,
  Community, Ultimate, JetBrains, Marketplace, Apache-2.0), or the `LICENSE` filename.
- Preserve the markdown structure exactly: same heading levels, same list shapes, the
  screenshot image reference `![screenshot](docs/screenshot.png)` and its blockquote, and
  the fenced `bash` code block verbatim.
- Preserve UI menu paths but translate them to the Spanish IntelliJ labels where they are
  standard: `File > New > Project…` -> `Archivo > Nuevo > Proyecto…`,
  `Settings > Plugins` -> `Ajustes > Plugins`. Keep the `▸` separator character used in
  the original.
- Use proper Spanish accents and punctuation throughout (¿ ¡ á é í ó ú ñ).
- Keep the tone concise and technical — do not add new sections or marketing prose.

## Done criteria

- `README.md` contains no English prose sentences (commands/product names excepted).
- Heading count and order match the original file.
- The `bash` code block is byte-identical to the original.

## Git workflow

Commit in the worktree: `docs: translate README to Spanish (plan 008)`

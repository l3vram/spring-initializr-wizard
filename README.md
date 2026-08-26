# Spring Initializr Wizard

A JetBrains plugin that creates Spring Boot projects from any Spring Initializr
server directly from the **New Project** wizard. Works in IntelliJ IDEA
**Community** and all IntelliJ-based IDEs — not just Ultimate.

> ![screenshot](docs/screenshot.png)

## Features

- New Project wizard entry for Spring Initializr alongside the built-in options.
- Point at any Initializr-compatible server (defaults to `https://start.spring.io`).
- Pick language, build tool, Java version, packaging, and dependencies.
- Generates a ready-to-open project on disk.
- Runs on IntelliJ IDEA Community (the built-in Spring wizard is Ultimate-only).

## Install

- **Marketplace:** search "Spring Initializr Wizard" in IDEA ▸ Plugins ▸ Marketplace.
- **From disk:** download the zip from the releases page and install via
  Settings ▸ Plugins ▸ ⚙ ▸ Install Plugin from Disk.

## Usage

1. File ▸ New ▸ Project… ▸ **Spring Initializr Wizard**.
2. Set the server URL (default `https://start.spring.io`).
3. Choose language / build tool / Java version / packaging.
4. Add the dependencies you need and click **Next**.
5. Pick a location and finish — the project is generated and opened.

## Configuration

The **Server URL** field lets you target a self-hosted or mirrored Initializr
instance (for air-gapped or corporate setups). Leave it at the default to use
the public service.

## FAQ

**How is this different from Ultimate's built-in Spring wizard?**
The built-in Initializr integration ships only with IntelliJ IDEA Ultimate. This
plugin brings the same flow to the free Community edition and other IntelliJ
platforms.

## Disclaimer

This plugin uses the public Spring Initializr API; not affiliated with VMware Tanzu/Broadcom. Spring and Spring Boot are trademarks of their respective owners.

## License

Apache-2.0. See `LICENSE`.

## Development

```bash
./gradlew runIde        # launch a sandbox IDE with the plugin installed
./gradlew buildPlugin   # produce the distributable zip
./gradlew verifyPlugin  # run the IntelliJ Plugin Verifier
```

## Acknowledgments

Built on top of [spring-io/initializr](https://github.com/spring-io/initializr),
the engine behind start.spring.io.

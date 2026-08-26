# Spring Initializr Wizard

[![Build](https://img.shields.io/badge/build-passing-brightgreen)](https://github.com/spring-init-io/spring-init-io)

A JetBrains IDE plugin that creates Spring Boot projects from any Spring
Initializr server — [https://start.spring.io](https://start.spring.io) by
default — directly from the New Project wizard. It runs in IntelliJ IDEA
Community Edition and all IntelliJ-based IDEs; it does not require Ultimate.

The wizard talks to a Spring Initializr server over HTTP, lets you pick
dependencies, and generates a ready-to-open project. This repository is the
plugin skeleton: it establishes a verified build baseline (`./gradlew build`,
`./gradlew test`, and `./gradlew verifyPlugin` all exit 0) on which the
real generation features are built in later plans.

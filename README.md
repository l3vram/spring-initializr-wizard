# Spring Initializr Wizard

Un plugin de JetBrains que crea proyectos Spring Boot desde cualquier servidor
Spring Initializr directamente desde el asistente **Nuevo Proyecto**. Funciona en
IntelliJ IDEA **Community** y en todos los IDEs basados en IntelliJ, no solo en
Ultimate.

> ![screenshot](docs/screenshot.png)

## Características

- Entrada del asistente Nuevo Proyecto para Spring Initializr junto a las opciones integradas.
- Apunta a cualquier servidor compatible con Initializr (por defecto `https://start.spring.io`).
- Selecciona lenguaje, herramienta de construcción, versión de Java, empaquetamiento y dependencias.
- Genera un proyecto listo para abrir en disco.
- Se ejecuta en IntelliJ IDEA Community (el asistente Spring integrado es solo para Ultimate).

## Instalación

- **Marketplace:** busca "Spring Initializr Wizard" en IDEA ▸ Plugins ▸ Marketplace.
- **Desde disco:** descarga el archivo zip desde la página de versiones e instala a través de
  Ajustes ▸ Plugins ▸ ⚙ ▸ Instalar Plugin desde Disco.

## Uso

1. Archivo ▸ Nuevo ▸ Proyecto… ▸ **Spring Initializr Wizard**.
2. Establece la URL del servidor (por defecto `https://start.spring.io`).
3. Elige lenguaje / herramienta de construcción / versión de Java / empaquetamiento.
4. Agrega las dependencias que necesitas y haz clic en **Siguiente**.
5. Elige una ubicación y finaliza, el proyecto se genera y abre.

## Configuración

El campo **URL del Servidor** te permite apuntar a una instancia de Initializr
alojada por ti o reflejada (para configuraciones aisladas o corporativas). Déjalo
en el valor predeterminado para usar el servicio público.

## Preguntas Frecuentes

**¿Cómo es diferente del asistente Spring integrado de Ultimate?**
La integración Initializr integrada solo se incluye con IntelliJ IDEA Ultimate. Este
plugin lleva el mismo flujo a la edición gratuita Community y otras plataformas de
IntelliJ.

## Descargo de Responsabilidad

Este plugin usa la API pública de Spring Initializr; no está afiliado con VMware Tanzu/Broadcom. Spring y Spring Boot son marcas registradas de sus respectivos propietarios.

## Licencia

Apache-2.0. Ver `LICENSE`.

## Desarrollo

```bash
./gradlew runIde        # launch a sandbox IDE with the plugin installed
./gradlew buildPlugin   # produce the distributable zip
./gradlew verifyPlugin  # run the IntelliJ Plugin Verifier
```

## Agradecimientos

Construido sobre [spring-io/initializr](https://github.com/spring-io/initializr),
el motor detrás de start.spring.io.

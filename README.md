<p align="center">
  <img src="assets/sketchware-Plus.png" alt="Sketchware Plus Logo" width="1024" height="1024" style="width: 30%; height: auto; aspect-ratio: 1 / 1;" />
</p>

# Sketchware Plus

[![GitHub contributors](https://img.shields.io/github/contributors/CilicaLab/Sketchware-Plus)](https://github.com/CilicaLab/Sketchware-Plus/graphs/contributors)
[![GitHub last commit](https://img.shields.io/github/last-commit/CilicaLab/Sketchware-Plus)](https://github.com/CilicaLab/Sketchware-Plus/commits/)
[![Total downloads](https://img.shields.io/github/downloads/CilicaLab/Sketchware-Plus/total)](https://github.com/CilicaLab/Sketchware-Plus/releases)
[![Telegram Group](https://img.shields.io/badge/Telegram-Join%20Community-blue?logo=telegram)](https://t.me/cilicalab)

Sketchware Plus is a community-driven enhancement of the original Sketchware, built upon the foundations of [**Sketchware Pro**](https://github.com/Sketchware-Pro/Sketchware-Pro). This project focuses on providing modern development tools and advanced AI integration to the Sketchware ecosystem.

## Community & Support

Want to try out the latest builds, discuss features, or request new additions? Join our official community on Telegram:
[**Join Cilica Lab on Telegram**](https://t.me/cilicalab)

## Key Features

### AI Assistant (SK Assistant)
Sketchware Plus integrates an advanced AI assistant to streamline the development process:
- Smart Code Generation: Create Java and Kotlin logic using natural language descriptions.
- Manifest and Security Specialist: Automated handling of AndroidManifest.xml injections and security auditing.
- Automated UI Refactoring: Modify layout XML files with safety through the SketchwareXmlBridge.
- Intelligent Debugging: Receive detailed analysis and suggested resolutions for compilation errors.

### Advanced Development Tools
- Modern SDK Support: Support for higher API levels and updated Android libraries.
- Kotlin Integration: Full support for Kotlin source files and compilation within projects.
- Enhanced Library Management: Integrated support for Jetpack and third-party dependencies.

## Architecture and Source Map

| Component | Responsibility |
| :--- | :--- |
| `a.a.a.ProjectBuilder` | Orchestrates the build and compilation pipeline |
| `a.a.a.Ix` | Core logic for AndroidManifest.xml generation |
| `a.a.a.Jx` | Java source code generator for Activities |
| `a.a.a.Lx` | Component and event listener logic generator |
| `a.a.a.Ox` | Layout XML generator and manager |
| `sketchware.plus.ai.AiClient` | Network client and JNI interface for AI backend communication |
| `sketchware.plus.ai.SkAssistantFragment` | Primary UI and chat interface for SK Assistant |
| `sketchware.plus.ai.ToolOrchestrator` | Autonomous agent engine managing the thought-action execution loop |
| `sketchware.plus.ai.ToolExecutor` | Executes tool calls with parallel read caching and sequential write execution |
| `sketchware.plus.ai.LogicIrBridge` | Bidirectional IR translator between Sketchware blocks and Java code |
| `sketchware.plus.ai.SketchwareXmlBridge` | Synchronizes AI-driven changes with the layout XML engine |
| `sketchware.plus.ai.SketchwareManifestBridge` | Generates and manages AI manifest injections |
| `sketchware.plus.ai.specialists.*` | Domain-specific handlers for code, layouts, manifests, and libraries |

> [!TIP]
> For a full breakdown of parameter specifiers, component inventories, and code generation mappings, see the [**Blocks Analysis Guide**](app/src/main/assets/Blocks_Analysis.md).

## Building and Contributing

### Building the Project
Building the application requires Gradle. For the optimal development experience, the use of Android Studio is recommended.

### Contribution Guidelines
1. Fork the repository and create a feature branch.
2. Implement changes, preferably within the `sketchware.plus` package.
3. Verify changes through build and runtime testing.
4. Submit a pull request with a detailed description of the modifications.

Note: Contributions should adhere to the existing codebase structure. The use of Java is preferred for core modifications unless Kotlin is required for specific functionality.

## Credits
This project is a mod of [**Sketchware Pro**](https://github.com/Sketchware-Pro/Sketchware-Pro). We are grateful to the Sketchware Pro team and the original Sketchware developers for their foundational work in the mobile development space.

## Disclaimer
Sketchware Plus is a community-led project and is not affiliated with the original Sketchware developers. It is provided for educational and community preservation purposes. We do not authorize the publication of Sketchware Plus on commercial application stores. 

For those wishing to support the original developers, please visit their [**Patreon page**](https://www.patreon.com/sketchware).

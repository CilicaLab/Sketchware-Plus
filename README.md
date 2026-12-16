<p align="center">
  <img src="assets/sketchware-Plus.png" alt="Sketchware Plus Logo" width="300" style="width: 30%; height: auto; aspect-ratio: 1 / 1;" />
</p>

<h1 align="center">Sketchware Plus</h1>

<p align="center">
  <b>Next-Generation Mobile Android IDE with Dual AI Acceleration: In-App SK Assistant & Embedded MCP Remote Server</b>
</p>

<p align="center">
  <a href="https://github.com/CilicaLab/Sketchware-Plus/graphs/contributors"><img src="https://img.shields.io/github/contributors/CilicaLab/Sketchware-Plus" alt="GitHub contributors"></a>
  <a href="https://github.com/CilicaLab/Sketchware-Plus/commits/"><img src="https://img.shields.io/github/last-commit/CilicaLab/Sketchware-Plus" alt="GitHub last commit"></a>
  <a href="https://github.com/CilicaLab/Sketchware-Plus/releases"><img src="https://img.shields.io/github/downloads/CilicaLab/Sketchware-Plus/total" alt="Total downloads"></a>
  <a href="https://t.me/cilicalab"><img src="https://img.shields.io/badge/Telegram-Join%20Community-blue?logo=telegram" alt="Telegram Group"></a>
</p>

---

**Sketchware Plus** is an advanced, community-driven enhancement of the mobile Android development environment, built on the solid foundation of [**Sketchware Pro**](https://github.com/Sketchware-Pro/Sketchware-Pro). Designed to revolutionize mobile app creation, Sketchware Plus bridges mobile block-based development with state-of-the-art Artificial Intelligence through **dual AI integrations**: the in-app **SK Assistant** and an embedded **Model Context Protocol (MCP) Remote Server**.

---

## Key Highlights & AI Capabilities

Sketchware Plus brings standard-setting AI capabilities directly to your mobile device and external development environments.

### 1. SK Assistant (In-App Autonomous AI)
An embedded, context-aware AI agent operating directly inside the Sketchware Plus editor UI:
- **Autonomous Tool Orchestration**: Uses a multi-step thought-action loop (`ToolOrchestrator`) to perform complex development tasks hands-free.
- **Smart Logic & Code Generation**: Converts natural language requests into typed Java/Kotlin statements, More Blocks, and event listeners.
- **Safe Layout XML Refactoring**: Modifies and optimizes view hierarchies using `SketchwareXmlBridge` without breaking layout parameters.
- **Automated Manifest & Security Auditing**: Handles `AndroidManifest.xml` permissions and component declarations safely.
- **Intelligent Compiler Error Resolution**: Analyzes compilation stack traces and automatically applies code and configuration fixes.

### 2. AI Remote Bridge (MCP Protocol Server)
An industry-first embedded **Model Context Protocol (MCP)** server running natively within the app:
- **External AI Integration**: Connect external AI assistants—such as **Claude Desktop**, **Cursor**, **Gemini CLI**, **Windsurf**, or custom LLM agents—directly to your running Sketchware Plus project.
- **Remote Tunneling**: Built-in `TunnelManager` provides instant secure public URLs for remote connectivity across network boundaries.
- **OAuth 2.1 & API Key Security**: Embedded RFC 9728 OAuth Authorization Server and static API key verification to protect remote access.
- **Rich Tool Registry**: Exposes over 30+ native IDE tools to external agents (Layout XML editing, Source block manipulation, Java Command Manager, Resource Manager, Build/Compilation runner, etc.).
- **Action Logging & 1-Tap Undo**: Every AI modification is logged with pre-mutation snapshots, enabling full state auditing and 1-tap undo functionality.

---

## Dual AI System Overview

| Feature | SK Assistant (In-App) | AI Remote Bridge (MCP) |
| :--- | :--- | :--- |
| **Execution Environment** | Embedded directly within Android app UI | External desktop/cloud LLMs via JSON-RPC 2.0 |
| **Protocol** | Native Assistant Engine & ToolOrchestrator | Standard Model Context Protocol (MCP / HTTP / SSE) |
| **Supported Clients** | On-device chat interface | Gemini CLI, Claude Desktop, Cursor, Windsurf, Custom MCP Clients |
| **Security & Auth** | Local App Session | OAuth 2.1 (RFC 9728) & Configurable API Key |
| **Safety & Audit** | Parallel read cache & sequential writes | Action Log with Pre-mutation Snapshots & 1-Tap Undo |
| **Project Automation** | Logic IR, XML, Manifest & Compilation | Full IDE toolsuite remote invocation |

---

## Connecting to the MCP Server

### 1. Gemini CLI Setup
Quickly connect Gemini CLI to your running Sketchware Plus project:
```bash
gemini mcp add --transport http --header "X-API-Key: YOUR_MCP_API_KEY" sketchware-plus https://<YOUR_TUNNEL_URL>/mcp
```

### 2. Standard MCP Client Configuration (`claude_desktop_config.json` / Cursor)
```json
{
  "mcpServers": {
    "sketchware-plus": {
      "url": "https://<YOUR_TUNNEL_URL_OR_LOCAL_IP>/mcp",
      "headers": {
        "X-API-Key": "YOUR_MCP_API_KEY"
      }
    }
  }
}
```

---

## Advanced Mobile IDE Features

- **Modern SDK & Java 8+ / D8 Support**: Support for modern Android API levels, D8 dexing, and Java language features (1.8 - 17).
- **Kotlin Integration**: Native support for Kotlin source files and compilation within mobile projects.
- **Enhanced Resource & Library Management**: Built-in support for Jetpack dependencies, custom resource folders, and local library exclusions/inclusions.
- **View Binding & Java Command Manager**: Modern view binding toggles and precise AST/anchor code manipulation tools.

---

## Architecture and Source Map

| Component | Responsibility |
| :--- | :--- |
| `a.a.a.ProjectBuilder` | Orchestrates the build and compilation pipeline |
| `a.a.a.Ix` | Core logic for `AndroidManifest.xml` generation |
| `a.a.a.Jx` | Java source code generator for Activities |
| `a.a.a.Lx` | Component and event listener logic generator |
| `a.a.a.Ox` | Layout XML generator and manager |
| **SK Assistant (In-App)** | |
| `sketchware.plus.ai.AiClient` | Network client and JNI interface for AI backend communication |
| `sketchware.plus.ai.SkAssistantFragment` | Primary UI and chat interface for SK Assistant |
| `sketchware.plus.ai.ToolOrchestrator` | Autonomous agent engine managing the thought-action execution loop |
| `sketchware.plus.ai.ToolExecutor` | Executes tool calls with parallel read caching and sequential write execution |
| `sketchware.plus.ai.LogicIrBridge` | Bidirectional IR translator between Sketchware blocks and Java code |
| `sketchware.plus.ai.SketchwareXmlBridge` | Synchronizes AI-driven changes with the layout XML engine |
| `sketchware.plus.ai.SketchwareManifestBridge` | Generates and manages AI manifest injections |
| **AI Remote Bridge (MCP)** | |
| `sketchware.plus.ai.mcp.McpServer` | Embedded HTTP / SSE JSON-RPC 2.0 MCP server |
| `sketchware.plus.ai.mcp.McpService` | Foreground service keeping the MCP server and tunnel active |
| `sketchware.plus.ai.mcp.TunnelManager` | Public URL tunneling service for remote MCP access |
| `sketchware.plus.ai.mcp.McpOAuthManager` | Embedded OAuth 2.1 Authorization Server (RFC 9728) |
| `sketchware.plus.ai.mcp.McpManagerActivity` | UI control panel for managing MCP status, keys, and logs |
| `sketchware.plus.ai.mcp.McpLog` | Action logger recording pre-mutation snapshots for 1-tap undo |
| `sketchware.plus.ai.mcp.mcptools.*` | Dedicated MCP tool registry and orchestrator |

> [!TIP]
> For a full breakdown of parameter specifiers, component inventories, and code generation mappings, see the [**Blocks Analysis Guide**](app/src/main/assets/Blocks_Analysis.md).

---

## Building and Contributing

### Building the Project
Building Sketchware Plus requires Gradle and JDK 17+. For the best development experience, use **Android Studio**.

1. Clone the repository:
   ```bash
   git clone https://github.com/CilicaLab/Sketchware-Plus.git
   ```
2. Open the project in Android Studio.
3. Build and assemble the APK:
   ```bash
   ./gradlew assembleDebug
   ```

### Contribution Guidelines
1. Fork the repository and create a descriptive feature branch.
2. Implement your changes, preferably adhering to the `sketchware.plus` package conventions.
3. Verify modifications through local compilation and runtime testing.
4. Submit a pull request detailing your improvements.

---

## Community & Support

Join our official community on Telegram to test latest nightlies, discuss architectural proposals, or request features:
[**Join Cilica Lab on Telegram**](https://t.me/cilicalab)

---

## Credits & Acknowledgments
Sketchware Plus is built upon the foundation of [**Sketchware Pro**](https://github.com/Sketchware-Pro/Sketchware-Pro). We extend our deep gratitude to the Sketchware Pro team and the original Sketchware developers for pioneering visual mobile app development on Android.

---

## Disclaimer
Sketchware Plus is an independent community preservation and enhancement project. It is not affiliated with, endorsed by, or sponsored by the original Sketchware development team. It is distributed solely for educational and non-commercial open-source development.

To support the original creators of Sketchware, please consider visiting their [**Patreon page**](https://www.patreon.com/sketchware).

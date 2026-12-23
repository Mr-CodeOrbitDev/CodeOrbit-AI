<p align="center"><img src="docs/banner.svg" alt="CodeOrbit banner"/></p>

<h1 align="center">CodeOrbit</h1>
<p align="center">A personal AI chat app for Android. Connect free AI models and teach them new abilities with importable skill files.</p>

<p align="center">
  <a href="https://github.com/Mr-CodeOrbitDev/CodeOrbit-AI/actions/workflows/build.yml"><img alt="Build" src="https://github.com/Mr-CodeOrbitDev/CodeOrbit-AI/actions/workflows/build.yml/badge.svg"></a>
  <a href="https://github.com/Mr-CodeOrbitDev/CodeOrbit-AI/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/Mr-CodeOrbitDev/CodeOrbit-AI"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <img alt="License" src="https://img.shields.io/badge/license-MIT-blue">
</p>

## About
CodeOrbit is a chat app that runs free AI models through OpenRouter. Models appear under CodeOrbit names (Orbit Nova, Orbit Pulsar, and so on). You can import skill files, and every enabled skill is added to the instructions the model receives, so replies follow your own rules, coding standards and workflows.

## Features
- Clean chat with animated orbit loader and smooth message transitions
- Model picker. The free model list is fetched live, so it never goes stale
- Skill import from `.md` and `.txt` files, with on/off switch and delete
- Chat history saved on your device
- Light blue, rounded design with a floating bottom bar and animated orb home screen

## Download
Get the latest APK from [Releases](https://github.com/Mr-CodeOrbitDev/CodeOrbit-AI/releases/latest). Allow "Install unknown apps" on your phone, then open the file.

## Getting started
1. Create a free key at [openrouter.ai/keys](https://openrouter.ai/keys).
2. Open CodeOrbit, go to **Settings**, paste the key and tap **Save key**.
3. Open **Skills** and import a skill file (optional).
4. Return to **Chat**, pick a model and start asking.

## Skills
A skill is a text or Markdown file with instructions, for example:

    # Kotlin review
    When I paste Kotlin code, check null safety, coroutines and naming. Reply with a short list of fixes.

Skills guide the model but do not raise its ability beyond what the chosen model can do. Free models have daily limits.

## Tech stack and packages
| Area | Package |
|---|---|
| Language | Kotlin 2.0.21 |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3 |
| Icons | androidx.compose.material:material-icons-core |
| Activity | androidx.activity:activity-compose 1.9.3 |
| State | androidx.lifecycle:lifecycle-viewmodel-compose 2.8.7 |
| Build | Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17 |
| Network | HttpURLConnection and org.json (no extra libraries) |

## Project structure
    app/src/main/java/com/codeorbit/app/
      MainActivity.kt      UI: chat, skills, settings, theme, animations
      ChatViewModel.kt     state, storage, skill import
      Data.kt              models, OpenRouter client
    app/src/main/res/      launcher icon, logo, colors
    docs/banner.svg        README banner
    .github/workflows/     build.yml (every push), release.yml (version tags)

## Build from source
Push to GitHub and run **Actions > Build APK**, or locally with JDK 17 and Gradle 8.9:

    gradle assembleDebug

The APK is at `app/build/outputs/apk/debug/`.

## Publish a release
    git tag v1.0.0
    git push origin v1.0.0

The **Release APK** workflow builds the app and attaches `CodeOrbit-v1.0.0.apk` to a new GitHub Release.

## Privacy
Your API key and chats stay on your device. Messages and enabled skills are sent to OpenRouter and the selected model provider to produce replies. Do not put secrets in chats or skills.

## Credits
AI access is provided through [OpenRouter](https://openrouter.ai). Underlying model providers keep their own license terms.

## License
MIT. See [LICENSE](LICENSE).

## Author
Built by [Mr-CodeOrbitDev](https://github.com/Mr-CodeOrbitDev).

## What's new in 1.1
- Five free providers (OpenRouter, Groq, Google Gemini, Cerebras, Mistral) with direct key links and automatic switching when a limit is reached
- Terminal-style design, `/help` and `/clear` commands, Memory page
- Connectors: GitHub (list, read, commit files) and a phone folder (list, read, write). Every write needs your approval

## What's new in 1.2
- Import skills directly as a `.zip` pack (or several files at once)
- Smart skill picking: with many skills on, the 3 most relevant are sent for each question
- `web_fetch` tool so the AI can read web pages, Stop button, Mistral provider
- Models that reject tools are remembered, so no wasted requests

## What's new in 1.3
- Multiple chat sessions (switch, create, delete from the Chat header)
- Live streaming replies with a Stop button
- MCP connector: add remote HTTPS MCP servers; their tools become available to the AI. Every MCP call asks for approval

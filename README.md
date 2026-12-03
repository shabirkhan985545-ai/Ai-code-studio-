# AI Code Studio (`ai-code-studio`)

An AI-powered native Android IDE and APK/AAB App Builder written in Kotlin and Jetpack Compose, powered by local Room storage, Gemini Developer API, and integrated GitHub + GitHub Actions CI/CD.

## Key Capabilities

- **One-Click AI App Creation**: Generate full multi-file Kotlin or Java Android projects from natural language with 7 real-time progress stages.
- **AI Coding Assistant & Project Memory**: Iteratively modify existing projects while preserving architecture and commit history.
- **Code Editor & AI Auto Bug Fix**: Multi-file editing with syntax highlighting, static diagnostics, version snapshots, and error-repair workflows.
- **GitHub & GitHub Actions Integration**:
  - Connect your GitHub account securely (Personal Access Token stored privately on-device).
  - Create or link a repository (such as `ai-code-studio`), automatically commit & push source changes, and browse commit history.
  - Trigger `.github/workflows/android-build.yml`, monitor live workflow status and build errors, and download/install real `.apk`, `.aab`, and source ZIP artifacts.

## GitHub Actions Release Signing Setup

To produce signed Release APKs (`assembleRelease`) and Release AABs (`bundleRelease`) in GitHub Actions, configure these repository secrets under **Settings -> Secrets and variables -> Actions**:

| Secret Name | Description |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded JKS/PKCS12 upload keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Signing key alias (use `upload` for AI Code Studio) |
| `ANDROID_KEY_PASSWORD` | Signing key password |

If release signing secrets are omitted, the workflow automatically builds and uploads `app-debug.apk` while noting that release signing is not configured.

## Local Build

Configure `GEMINI_API_KEY` in `.env` (or AI Studio Secrets panel), then run:

```bash
./gradlew assembleDebug
```

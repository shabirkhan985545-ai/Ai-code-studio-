# AI Code Studio (`ai-code-studio`)

An AI-powered native Android IDE and APK/AAB App Builder written in Kotlin and Jetpack Compose, with Firebase Auth, Firestore sync, Firebase AI Logic, and integrated GitHub + GitHub Actions CI/CD.

## Key Capabilities

- **One-Click AI App Creation**: Generate full multi-file Kotlin or Java Android projects from natural language with 7 real-time progress stages.
- **AI Coding Assistant & Project Memory**: Iteratively modify existing projects while preserving architecture and history.
- **Code Editor & AI Auto Bug Fix**: Multi-file editing with syntax highlighting, static diagnostics, version snapshots, and error-repair workflows.
- **APK & AAB Build Center + Signing Manager**: Local Android package/bundle packaging and PKCS12/JKS keystore configuration.
- **GitHub & GitHub Actions Integration**:
  - Connect your GitHub account securely (Personal Access Token stored privately on-device).
  - Create or link a repository (such as `ai-code-studio`), push source files, and inspect commit history.
  - Trigger `.github/workflows/android-build.yml`, monitor live job status and build errors, and download/install compiled `.apk` and `.aab` artifacts.

## GitHub Actions Release Signing Setup

To produce signed Release APKs (`assembleRelease`) and Release AABs (`bundleRelease`) in GitHub Actions, configure these repository secrets under **Settings -> Secrets and variables -> Actions**:

| Secret Name | Description |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded JKS/PKCS12 upload keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Signing key alias (defaults to `upload`) |
| `ANDROID_KEY_PASSWORD` | Signing key password |

If release signing secrets are omitted, the workflow automatically builds and uploads `app-debug.apk` while noting that release signing is not yet configured.

## Local Build

```bash
./gradlew assembleDebug
```

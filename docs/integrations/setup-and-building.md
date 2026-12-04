# 1. Installing, Building & Rebranding

This guide covers installing the pre-built APK on your HP Googlebook 14 (Googlebook OS / Android 17), setting up a local development/test environment on Windows or Linux, automated GitHub Actions release builds, and single-point rebranding.

---

## 1. Installing Artemis Desktop on Your Googlebook (End-User Setup)

### Prerequisites
* An **HP Googlebook 14** (or any `arm64-v8a` Android 14–17 desktop device; `minSdk = 26`, `targetSdk = 35`).
* The latest `arm64-v8a` APK downloaded from your GitHub repository's **Actions → Build Artemis Desktop APK → Artifacts** (or **Releases**).

### Step-by-Step Installation
1. Open the **Files** app on your Googlebook and navigate to **Downloads**.
2. Locate the downloaded `.apk` file (for example, `app-nonRoot_game-release.apk` or `app-nonRoot_game-debug.apk`).
3. Click the `.apk` file to launch the Android Package Installer.
4. If Googlebook OS displays *"For your security, your device isn't allowed to install unknown apps from this source"*:
   * Click **Settings** on the prompt.
   * Toggle **Allow from this source** to **On**.
   * Click the Back arrow and click **Install**.
5. Click **Open** when installation finishes.
6. If prompted for **Notifications** permission, click **Allow** (used for active stream status and background service stability).

### Verify Installation
* Confirm **Artemis Desktop** appears in your Googlebook OS app launcher and opens in a desktop window showing the **Nocturne Glass & Ember** split-view library.
* Open the left sidebar and click **Diagnostics** → verify **Native Panel** reports your Googlebook display resolution and refresh rate (e.g., `120 Hz`).

---

## 2. Local Development & Unit Testing (Windows PowerShell & Linux)

### Prerequisites
* **Git** (with GitHub authentication configured).
* **JDK 17** (e.g., Eclipse Temurin 17) with `JAVA_HOME` set.
* **Android SDK** with `platforms;android-36` and `build-tools;35.0.0` installed.
* **Not required locally for Kotlin/Java changes:** Android NDK and release keystores (GitHub Actions compiles NDK/JNI and signs APKs automatically).

### Step-by-Step Clone & SDK Configuration

**Windows (PowerShell):**
```powershell
git clone --recursive https://github.com/Tortugas12/ArtemisDesktop.git
Set-Location .\ArtemisDesktop
```
Create a gitignored `local.properties` file in the repo root (if `ANDROID_HOME` is not set):
```properties
sdk.dir=C\:\\Users\\<YourUsername>\\AppData\\Local\\Android\\Sdk
```

**Linux / Googlebook OS Linux VM:**
```bash
git clone --recursive https://github.com/Tortugas12/ArtemisDesktop.git
cd ArtemisDesktop
```

### Run the Unit Test Suite

**Windows (PowerShell):**
```powershell
.\gradlew.bat :app:testNonRoot_gameDebugUnitTest --no-daemon
```

**Linux / macOS:**
```bash
./gradlew :app:testNonRoot_gameDebugUnitTest --no-daemon
```

> **Important (ARM64 Linux VM):** Do **not** run `assemble*` or `bundle*` locally on an ARM64 Linux VM—Android build tools/NDK binaries target `x86_64`. Validate with `:app:testNonRoot_gameDebugUnitTest`, then push to GitHub so GitHub Actions builds the APK.

---

## 3. Automated GitHub Actions APK Builds & Release Signing

Every push to `main`, any `feature/*` branch, or any `v*` tag triggers `.github/workflows/build-release-apk.yml`, which:
1. Runs `./gradlew :app:testNonRoot_gameDebugUnitTest :app:lintNonRoot_gameDebug --no-daemon`.
2. Builds the `arm64-v8a` Debug APK (`assembleNonRoot_gameDebug`).
3. If signing secrets are configured, builds the signed Release APK (`assembleNonRoot_gameRelease`).
4. Uploads APKs as downloadable GitHub Actions artifacts.

### Configuring Release Signing Secrets (One-Time)
In your GitHub repo, go to **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Value |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded contents of your `.jks` keystore (`[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))` in PowerShell) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias inside the `.jks` file |
| `KEY_PASSWORD` | Key password |

Never commit `.jks`, `.keystore`, or `keystore.properties` to Git (enforced by `.gitignore`).

---

## 4. Single-Point Rebranding (`gradle.properties`)

You can change the display name, package ID, or deep-link URI scheme in one file—`gradle.properties`:

```properties
ARTEMIS_DESKTOP_APP_NAME=Artemis Desktop
ARTEMIS_DESKTOP_APP_ID=dev.tortugas.artemis.desktop
ARTEMIS_DESKTOP_SCHEME=artemisdesktop
```

These values propagate automatically to `BuildConfig`, `AndroidManifest.xml`, `PosterContentProvider`, `FileProvider`, and `DesktopLaunchTrampolineActivity`.

---

## 5. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| `SDK location not found` when running Gradle | Missing `ANDROID_HOME` or `local.properties` | Create `local.properties` in the repo root with `sdk.dir=...` (escape backslashes on Windows: `C\:\\...`). |
| `Unsupported class file major version` | Running JDK 21+ instead of JDK 17 | Set `JAVA_HOME` to a JDK 17 installation and reopen your terminal. |
| `App not installed as package appears to be invalid` on Googlebook | Trying to install a Debug APK over a Release APK (signature mismatch) | Uninstall the existing Artemis Desktop app first, then install the new APK. |
| `git clone` fails or missing `moonlight-common-c` headers | Cloned without `--recursive` | Run `git submodule update --init --recursive` inside the repo root. |

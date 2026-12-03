# Setup, Building & Host Permissions

## 1. Repository & Upstream Setup

Artemis Desktop is maintained in `https://github.com/Tortugas12/ArtemisDesktop` as a standalone fork of `ClassicOldSong/moonlight-android` (`moonlight-noir` branch).

```bash
git clone --recursive https://github.com/Tortugas12/ArtemisDesktop.git
cd ArtemisDesktop
git remote add upstream https://github.com/ClassicOldSong/moonlight-android.git
```

To pull future upstream Apollo/Artemis protocol updates:
```bash
git fetch upstream
git merge upstream/moonlight-noir
```

## 2. Local Build Requirements

* **JDK:** 17+
* **Android SDK & NDK:** Configured in `local.properties` (never committed to Git).
* **Target ABI (v1):** `arm64-v8a` (optimized for HP Googlebook 14 / Snapdragon X Elite). To add Intel/AMD x64 support later, add `"x86_64"` to `abiFilters` in `app/build.gradle`.

Build and test locally:
```bash
./gradlew :app:testNonRootDebugUnitTest
./gradlew :app:assembleNonRootDebug
```

## 3. Rebranding (Single-Point Configuration)

You can rename the app, package ID, or deep-link URI scheme in one place inside `gradle.properties`:

```properties
ARTEMIS_DESKTOP_APP_NAME=Artemis Desktop
ARTEMIS_DESKTOP_APP_ID=dev.tortugas.artemis.desktop
ARTEMIS_DESKTOP_SCHEME=artemisdesktop
```

Because the package ID is distinct from stock Artemis, both apps can be installed side-by-side on the same device.

## 4. Release Signing (CI & Local)

* **GitHub Actions CI:** `.github/workflows/build-release-apk.yml` builds signed `arm64-v8a` release APKs using repository Encrypted Secrets (`RELEASE_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
* **Local Signing:** Keep any local `.jks`/`.keystore` and `keystore.properties` outside Git (enforced by `.gitignore`).

## 5. Vibepollo & Apollo Host Permissions (Important!)

Because Artemis Desktop uses its own `applicationId`, **Vibepollo** and **Apollo** treat it as a newly paired client. After pairing via PIN or OTP:

1. Open your **Vibepollo** (or Apollo) Web UI on your gaming PC.
2. Go to the **Clients / Paired Devices** tab and select your Googlebook entry.
3. Enable **Launch Apps**, **Mouse Input**, **Keyboard Input**, and **Controller Input** permissions (otherwise launching an app will return `403 Permission Denied`).
4. Ensure **Virtual Display** is enabled for your Desktop / Game entries so Artemis Desktop can match your laptop or external monitor's native resolution and refresh rate automatically.

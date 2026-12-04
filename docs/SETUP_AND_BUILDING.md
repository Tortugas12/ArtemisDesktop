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

## 2. Local Validation & CI APK Builds

* **JDK:** 17+
* **Target ABI (v1):** `arm64-v8a` (optimized for HP Googlebook 14 / Snapdragon X Elite).
* **Unit Tests (local Linux VM or workstation):**
```bash
./gradlew :app:testNonRoot_gameDebugUnitTest
```
* **APK Packaging:** On ARM64 Linux VMs, skip local `assemble*` builds and push to GitHub—GitHub Actions automatically builds and signs the `arm64-v8a` APK.

## 3. Rebranding (Single-Point Configuration)

Rename the app, package ID, or deep-link URI scheme in one place inside `gradle.properties`:

```properties
ARTEMIS_DESKTOP_APP_NAME=Artemis Desktop
ARTEMIS_DESKTOP_APP_ID=dev.tortugas.artemis.desktop
ARTEMIS_DESKTOP_SCHEME=artemisdesktop
```

## 4. Release Signing (CI & Local)

* **GitHub Actions CI:** `.github/workflows/build-release-apk.yml` builds signed `arm64-v8a` release APKs using repository Encrypted Secrets (`RELEASE_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
* **Local Signing:** Keep any local `.jks`/`.keystore` and `keystore.properties` outside Git (enforced by `.gitignore`).

## 5. Vibepollo & Apollo Host Permissions

Because Artemis Desktop uses its own `applicationId`, **Vibepollo** and **Apollo** treat it as a newly paired client. After pairing via PIN or OTP:

1. Open your **Vibepollo** (or Apollo) Web UI on your gaming PC.
2. Go to **Clients / Paired Devices** and select your Googlebook entry.
3. Enable **Launch Apps**, **Mouse Input**, **Keyboard Input**, and **Controller Input** permissions.
4. Enable **Virtual Display** so Artemis Desktop can match your window and display resolution automatically.

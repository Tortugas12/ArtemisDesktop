# 6. OdinDeck & External Launcher Integration

Artemis Desktop exposes a frozen Android deep-link contract (`DesktopLaunchTrampolineActivity`) so external launchers—such as [OdinDeck](https://github.com/Tortugas12/OdinDeck) (`rev_18` Desktop & Googlebook OS update), desktop shortcuts, or ADB scripts—can launch games or remote desktop sessions directly without tight coupling or GPLv3 license mixing.

---

## 1. Prerequisites

* **Artemis Desktop** is installed and already paired with your Vibepollo/Apollo host (see [`vibepollo-host.md`](vibepollo-host.md)).
* Know your host's **UUID**, **hostname**, or **LAN/Tailscale IP**, and the target app's **numeric ID** or **exact title**.

---

## 2. Deep-Link URI Format

```text
artemisdesktop://launch?host=<hostUuidOrAddress>&app=<appIdOrName>&mode=<auto|desktop|gaming>&window=<fullscreen|borderless|windowed>&vd=<true|false>&width=<int>&height=<int>&fps=<int>&returnPackage=<packageName>
```

*(If `ARTEMIS_DESKTOP_SCHEME` is customized in `gradle.properties`, replace `artemisdesktop` with your configured scheme.)*

### Query Parameters

| Parameter | Required | Allowed Values / Range | Behavior |
| :--- | :---: | :--- | :--- |
| `host` | **Yes** | Host UUID, hostname, or LAN/Tailscale IP | Resolves the paired Vibepollo/Apollo host, with or without a port (`192.168.1.50:47989`) (sends Wake-on-LAN first if offline and *Auto-Wake on Deep-Link* is enabled). |
| `app` | **Yes** | Numeric host app ID or exact URL-encoded app title | Target app to launch. Titles match exactly, ignoring upper and lower case; an app the host doesn't have is refused (e.g., `Virtual%20Desktop`, `Playnite`, or `101`). |
| `mode` | No | `auto` (default), `desktop`, `gaming` | Overrides initial `InputMode`; `auto` picks `desktop` for Virtual Desktop / Desktop and `gaming` for games. |
| `window` | No | `fullscreen`, `borderless`, `windowed` | Overrides default window mode for this launch. |
| `vd` | No | `true`, `false` | Forces Vibepollo/Apollo Virtual Display on or off for this session. |
| `width` | No | `640..7680` | Requested virtual display width in pixels. Needs `height` too. |
| `height` | No | `480..4320` | Requested virtual display height in pixels. Needs `width` too. |
| `fps` | No | `30..240` | Optional requested stream refresh rate. |
| `returnPackage` | No | Android package name (e.g., `dev.tortugas.odindeck`) | Optional caller app to refocus automatically when the stream disconnects cleanly (if *Return Focus to Caller App on Exit* is enabled in *Settings → Integrations*). |

*Forward-compatibility guarantee:* Unknown query parameters are safely ignored. Parameters you leave out use the choices saved for that app, then your general settings.

### When Artemis Desktop Asks First

Any web page or app can send a launch link, so Artemis Desktop checks who sent it:

| Sender | What happens |
| :--- | :--- |
| OdinDeck (`dev.tortugas.odindeck`), a home screen or launcher, ADB | Starts straight away |
| A browser, a chat app, or a sender Android can't name | Asks **Launch** or **Cancel**, naming the PC and app. Nothing is sent to the PC before you answer |

**For launcher developers:** Android doesn't always tell an app who opened it. To be recognised, start the link with `startActivityForResult`, or on Android 14 and later share your identity with `ActivityOptions.setShareIdentityEnabled(true)`. Don't add the `BROWSABLE` category. If the sender still can't be identified, the prompt appears.

---

## 3. Step-by-Step Setup in Settings

1. Open **Artemis Desktop → Settings → Integrations**.
2. Click **Copy Sample URI** to copy a pre-formatted example matching your configured URI scheme.
3. Configure your preferred launcher behavior:
   * **Return Focus to Caller App on Exit:** **On** (returns focus to OdinDeck or the `returnPackage` app when you close a stream).
   * **Auto-Wake Host (WoL) on Deep-Link Launch:** **On** (automatically sends a Wake-on-LAN packet if the target host is sleeping).

---

## 4. Testing & Verification via ADB

Connect your Googlebook via ADB (USB or Wireless Debugging) and run either command:

**Launch Virtual Desktop (Windowed, Desktop Mode, Virtual Display On):**
```bash
adb shell am start -a android.intent.action.VIEW \
  -d "artemisdesktop://launch?host=192.168.1.50&app=Virtual%20Desktop&mode=desktop&window=windowed&vd=true"
```

**Launch a Game (Fullscreen, Gaming Mode, Return to OdinDeck on Exit):**
```bash
adb shell am start -a android.intent.action.VIEW \
  -d "artemisdesktop://launch?host=192.168.1.50&app=Playnite&mode=gaming&window=fullscreen&vd=true&fps=120&returnPackage=dev.tortugas.odindeck"
```

*(In Windows PowerShell, wrap the `-d` URL in single quotes `'...'` so PowerShell doesn't interpret `&` as a command operator.)*

---

## 5. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Error: *"Launch link is missing required 'host' / 'app' parameter"* | Missing or empty query parameter, or unescaped `&` in PowerShell | Ensure both `host=` and `app=` are present; quote the full URI in single quotes in PowerShell (`'artemisdesktop://...'`). |
| Error: *"Invalid width / height / fps"* | Only one of `width` and `height` was given, or a value is outside allowed bounds (`width: 640..7680`, `height: 480..4320`, `fps: 30..240`) | Pass valid integer bounds or omit the optional parameter to use your saved Display preset. |
| App name with spaces fails to match | Unencoded spaces in URI | URL-encode spaces as `%20` (e.g., `Virtual%20Desktop`) or pass the numeric app ID. |
| Deep link opens Artemis Desktop but doesn't launch the game | Host isn't paired yet or is offline without WoL | Pair the host in Artemis Desktop first, verify it shows **ONLINE**, and check **Logs** in the left sidebar for exact resolution details. |
| Focus doesn't return to OdinDeck on exit | Missing `returnPackage` param or setting disabled | Include `&returnPackage=dev.tortugas.odindeck` and enable **Return Focus to Caller App on Exit** in *Settings → Integrations*. |

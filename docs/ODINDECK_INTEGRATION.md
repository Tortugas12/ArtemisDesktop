# OdinDeck & External Launcher Integration

Artemis Desktop exposes a frozen Android deep-link contract so external launchers—such as [OdinDeck](https://github.com/Tortugas12/OdinDeck) (`rev_18` Desktop & Googlebook OS update)—can launch games or remote desktop sessions directly without tight coupling or license mixing.

## 1. Deep-Link URI Format

```text
artemisdesktop://launch?host=<hostUuidOrAddress>&app=<appIdOrName>&mode=<auto|desktop|gaming>&window=<fullscreen|borderless|windowed>&vd=<true|false>&width=<int>&height=<int>&fps=<int>&returnPackage=<packageName>
```

*(If `ARTEMIS_DESKTOP_SCHEME` is customized in `gradle.properties`, replace `artemisdesktop` with your configured scheme.)*

## 2. Query Parameters

| Parameter | Required | Values / Range | Behavior |
| :--- | :---: | :--- | :--- |
| `host` | Yes | Host UUID, hostname, or LAN/Tailscale IP | Resolves the paired Vibepollo/Apollo host (optionally sending Wake-on-LAN if offline). |
| `app` | Yes | Numeric host app ID or exact app title (URL-encoded) | Target application to launch (e.g., `Playnite`, `Virtual%20Desktop`, or numeric ID). |
| `mode` | No | `auto` (default), `desktop`, `gaming` | Overrides initial `InputMode`; `auto` selects `desktop` for Virtual Desktop / Desktop and `gaming` for games. |
| `window` | No | `fullscreen`, `borderless`, `windowed` | Overrides default window mode for this launch. |
| `vd` | No | `true`, `false` | Forces Vibepollo/Apollo Virtual Display on or off for this session. |
| `width` | No | `640..7680` | Optional requested virtual display width in pixels. |
| `height` | No | `480..4320` | Optional requested virtual display height in pixels. |
| `fps` | No | `30..240` | Optional requested stream refresh rate. |
| `returnPackage` | No | Android package name | Optional caller package (e.g., OdinDeck) to refocus when the stream exits cleanly. |

Unknown query parameters are ignored safely for forward compatibility.

## 3. Quick Verification via ADB

Test the deep-link contract directly on your HP Googlebook once the APK is installed:

```bash
adb shell am start -a android.intent.action.VIEW \
  -d "artemisdesktop://launch?host=192.168.1.50&app=Virtual%20Desktop&mode=desktop&window=windowed&vd=true"
```

# Artemis Desktop: emulator audit

**Date:** 30 December 2026. **Build:** `main` as of that date, release build signed with a test key, x86_64.
**Scope:** report only. Nothing under `app/` was changed.

## Verdict

**Not ready to rely on yet, but close.** Two bugs crash the app outright, and seven more get in the way of everyday use: launching, minimising, opening the library and using links. Most trace back to one or two places in the code, and several look like small fixes.

The core is sound. When a launch succeeds, streaming, shortcuts, the Command Island, clipboard, pairing and Meta key handling mostly work as described, and 63 connect/disconnect cycles in a row leaked nothing.

**Fix first:** C1, H1, H3, H4. They are the ones you would meet in normal use.

| Area | Rating | Why |
|---|---|---|
| Streaming stability | Poor | A 2 to 5 second network gap crashes the app every time |
| Launching | Poor | Full-screen launches can fail with a false firewall error |
| Library | Fair | Empty after every cold start; breaks at some window widths |
| Deep links | Poor | A malformed link crashes the app; launching by app name never works |
| Pairing and hosts | Fair | Pairing works well; hosts can't be removed, and offline hosts look unpaired |
| Input and shortcuts | Good | Shortcuts, Meta key, mouse buttons and four controllers all work |
| Command Island | Good | Every button tested works; only 5 server commands show, and a controller can't move in it |
| Display and scaling | Good | Every preset, aspect and scale tested reached the host correctly |
| Clipboard | Fair | Works, but two sync systems run at once |
| Settings | Good | Every control saves and restores; a few have no effect |
| Leaks and endurance | Good, partly untested | No leak in 63 cycles; the 2-hour soak was not run |

## How to read this

- **Confirmed:** happened on the emulator at least twice, or every time it was tried. Rates are given.
- **From code:** found by reading the source or in desktop unit tests, and not proven on a device.
- **Intermittent:** real, with the rate given.
- The PC was simulated: real Sunshine on Linux, with a stand-in for Vibepollo-only features.
- Emulator timings do not predict Googlebook timings.

---

## Critical

### C1. A short network gap crashes the app
**Confirmed: 28 of 28.** Also crashed in all 3 runs with bandwidth limited to 5 Mbps, and in ordinary slow streams with no fault injected.

| Outage | Result |
|---|---|
| 1 s | Video returns (2/2) |
| 2 s | Crash (24/24) |
| 3 s and 5 s | Crash (4/4) |
| 8 s and 12 s | "Connection terminated. Error code: -1" (4/4) |

- **Repeat:** start any stream, block the PC's traffic for 3 seconds, then restore it.
- **Expected:** the picture freezes, then continues.
- **Cause:** `MediaCodecDecoderRenderer.java:1483-1499`. After 1.2 s without a frame, a watchdog calls `videoDecoder.flush()` from the render thread. That invalidates the buffer the network thread still holds, and `submitDecodeUnit` (from about line 2142) then throws `IllegalStateException: buffer is inaccessible`, which nothing catches.
- **Fix:** ask for recovery through the existing safe path (about lines 810-837), which stops both threads and clears `nextInputBuffer`, or remove the watchdog flush.
- **Why it will matter on your Googlebook:** this is how Android's decoder works, not an emulator quirk. A Wi-Fi roam or a PC hiccup could trigger it.

### C2. A damaged settings file stops the app from ever opening
**Confirmed: 12 of 12** starts, with three kinds of damage: cut-off file, unknown value, not JSON.

- **Expected:** fall back to defaults and say so.
- **Cause:** `DesktopPrefsRepository.kt:25` runs `loadInitial()` before `_lastLoadError` (line 28) exists. The error path at line 48 then hits a null pointer.
- **Effect:** the only way out is clearing the app's data, which also loses pairings. A future version that writes a value this one doesn't know would trigger it after a downgrade.
- **Fix:** move line 28 above line 25.

---

## High

### H1. Full-screen launches fail with a false "check your firewall" error
**Confirmed; rate depends on speed.**

| Test | Failed |
|---|---|
| Full-screen deep links, app closed | 18 of 22 |
| Full-screen launches from a freshly opened library, two runs | 19 of 32 |
| Dedicated launch test, all kinds | 0 of 32 (one reconnected and recovered, 2 pixels short) |
| Windowed launches in that test | 0 of 16 |

Counted across every log where the test host was up and the test didn't resize the window itself: when the app restarted its own stream screen while connecting, 73 launches failed and 5 connected. When it didn't, 309 connected and 1 failed, and that one was the test host crashing.

- **Cause:** the stream opens as a window, then goes full screen. `DesktopSessionHost.kt:112-119` ignores size changes for only the first 1.5 s. If the switch takes longer, the app thinks you resized the window and reconnects (`triggerResizeReconnect`, line 287) while the first connection is still starting.
- **Fix:** ignore size changes until the stream is connected and the chosen window mode has been reached, instead of using a fixed time.
- **Also:** the message blames your firewall and says your network is "blocking Artemis". Neither is true here.
- **On your Googlebook:** probably rarer, as it should be faster. Not measured.

### H2. A stream can keep running with no window, and block the next launch
**Confirmed, intermittent.** Closing while connecting: 1 of 12. Resizing while connecting: 2 of 12. A storm of 200 resizes: 1 of 2.

- **What happens:** the window closes, but video and audio start anyway. The next launch sits on "Establishing Connection" until the app is force-stopped. In the worst run, 34 hidden stream screens built up.
- **Cause:** `connecting` in `Game.java:191` is never set to `true`. `stopConnection()` (line 3497) therefore does nothing during a connection, and the lock in `NvConnection.java:448` is never released.
- **Fix:** set `connecting = true` before starting the connection, and cancel the native connection attempt on close. Fixing H1 also removes the most common trigger.

### H3. The library is empty after every cold start
**Confirmed: 12 of 12** in the dedicated test over two runs, and in nearly every other suite.

- **Repeat:** pair a PC, close the app fully, open it.
- **Expected:** the PC's apps appear. **Actual:** "No Matching Apps / Adjust search" until you click the PC or Refresh, or switch away and back.
- **Cause:** `ComputerServiceBridge.kt:129-133`. The first refresh gives up because the background service isn't connected yet, and nothing tries again.
- **Fix:** refresh the selected host once the service connects. Show "Loading" rather than "No Matching Apps".

### H4. Minimising the stream, or going to the home screen, ends it
**Confirmed.** Minimise 3 of 3. Home: every run (3 of 3).

- **Expected in a desktop app:** the stream keeps running or pauses, and comes back when restored.
- **Actual:** the stream window is gone. The PC app keeps running and must be resumed from the library.
- **Cause:** `Game.onStop()` (`Game.java:1781`) stops the connection and closes the screen, which made sense on phones.
- **Fix:** for desktop streams, stay connected (perhaps pausing video) or reconnect automatically on restore.

### H5. A malformed deep link crashes the app
**Confirmed: 12 of 12**, with `?host=%` and `%zz`.

- **Cause:** `DesktopLaunchContract.kt:178` calls `URLDecoder.decode` with nothing catching a bad escape.
- **Why it matters:** any web page or app can open these links. A *valid* link also starts a stream straight away, with no confirmation.
- **Fix:** catch the error and show the existing "invalid link" message. Consider confirming links that come from a browser.

### H6. Deep links by app name never work
**Confirmed: every attempt in every run**, app open or closed, plain and Unicode names. Numeric IDs work.

- **Actual:** nothing happens, and no message appears. The docs and the in-app sample say names work.
- **Cause:** the app list hasn't been loaded when the link is handled, so the name resolves to ID 0 and the stream screen closes silently.
- **Fix:** fetch the host's app list before resolving a name, and show an error if there's no match.

### H7. The library layout breaks at common window widths
**Confirmed** across 18 widths.

| Setup | Broken widths (dp) |
|---|---|
| Mouse and keyboard | 500 and below; 960 to 1060 |
| Controller connected | 580 and below; around 960 |

- **Actual:** the search box becomes a sliver, and at 960 to 1000 the app cards are pushed off the bottom. Half of a 1920-wide screen is exactly 960.
- **Cause:** `LibraryScreen.kt:84-86`. The details panel appears at 960 while the full sidebar is still showing.
- **Fix:** collapse the sidebar below about 1100 when the panel is visible, and give the search box a minimum width.

---

## Medium

| # | Finding | Evidence | Where / suggested fix |
|---|---|---|---|
| M1 | **Metered networks silently cut bitrate to a quarter.** 15 Mbps became 3.4 Mbps with no notice and no setting. | Confirmed 4/4 | `PreferenceConfiguration.java:844`. Show it, and make it optional |
| M2 | **Two clipboard syncs run at once.** Copied text is sent to the PC twice at stream start, and text from the PC can be sent back. | Confirmed 2 runs | `DesktopPrefsRepository.kt:125` switches on the old sync (`Game.java:3756`, `4284`). Turn it off for desktop streams |
| M3 | **A controller alone can't launch anything.** Focus sticks in the search box and A does nothing, although the bar says "A Launch". | Confirmed 3 runs | Give the first app card focus when a controller is active |
| M4 | **A controller can open the Command Island but not move in it.** | Confirmed 3 runs | `DesktopSessionHost.kt:192`. Nothing requests focus |
| M5 | **"New Window" opens full screen** when the library is full screen. | Confirmed 2 runs | Set launch bounds and windowing mode |
| M6 | **After a longer dropout there's only "Error code: -1".** No explanation, no Reconnect button. | Confirmed 4/4 | Offer Reconnect; explain in words |
| M7 | **Deep links ignore some options:** `fps`, `width` without `height`, and an app's saved virtual display choice. An unknown app ID starts a stream anyway. | Confirmed 2 runs | `DesktopLaunchTrampolineActivity` |
| M8 | **A paired PC that is off looks unpaired** ("Tap to Pair"), and links to it say "not paired". | Confirmed 3 runs | `DesktopRailAndBars.kt:89`. Check online state first |
| M9 | **The stats overlay shows "0 FPS, Decode 0.0 ms"** while video plays. The codec name is missing too. | Confirmed 3 times | Turn on the decoder's stats whenever the overlay is shown |
| M10 | **Turning Natural Scrolling off does nothing** for a captured trackpad. | Confirmed 2/2 | `PointerDispatchHelper.dispatchScrollAxes` never receives the setting |
| M11 | **There is no way to remove a PC.** | Confirmed 4 runs | Add Remove to the host's menu |
| M12 | **The last-used PC isn't remembered.** | Confirmed 15/16 | Save the selected host |
| M13 | **Add Host refuses `address:port` and URLs.** Needed if you change Vibepollo's ports. | Confirmed 4 runs | Parse the port |
| M14 | **"Save for Next Launch" reconnects immediately.** | Confirmed 2 runs | `DesktopSessionHost.kt:286` |
| M15 | **Only the first 5 server commands appear** on the Command Island. | Confirmed 4 times | Scroll or wrap the row |
| M16 | **Some controls are out of reach in small windows or with large text.** Diagnostics and Logs at 640×480; settings Close and Logs at 960 wide with 200% text. | Confirmed 3 runs | Make the rail and dialogs scroll |
| M17 | **Some controls have no screen-reader label:** compact host button, search box, settings switches. | Confirmed | Add content descriptions |
| M18 | **Fast mouse movement may be partly lost.** If several movements arrive together only the last is used; the older code adds them up. | From code; size unmeasured | `PointerDispatchHelper.dispatchCaptured`. Sum the event history |
| M19 | **The pairing key can go into device backups.** Only shared preferences are excluded, not `client.key`. | From code | Exclude the key and certificate in both backup rule files |

## Low

| # | Finding | Evidence |
|---|---|---|
| L1 | Two settings do nothing: `muteWhenUnfocused` and `captureSystemKeysInGaming` | From code |
| L2 | A wrong OTP passphrase says "Confirm the host is not in-game" | Confirmed 3 runs |
| L3 | A host that sends two apps with the same ID crashes the library (`LibraryScreen.kt:122`) | Confirmed 2 runs; rare in practice |
| L4 | Pairing is lost if the app is killed the instant it finishes | Intermittent, 3 of 9; never when killed 1 s later or more |
| L5 | A missing app list (HTTP 404) shows the raw request address, with the device ID in it, as the error | Confirmed 2 runs |
| L6 | An unreadable reply from the PC ends in a timeout that blames the firewall | Confirmed once |
| L7 | At 640×480 the Command Island's Close button is a blank sliver | Confirmed once |
| L8 | Tapping a settings label doesn't flip its switch | Confirmed |
| L9 | "Connected Devices (4)" lists two | Confirmed once |
| L10 | An HDR10 message appears at every launch | Confirmed |
| L11 | The settings preview uses the full screen size for windowed output | From code |
| L12 | Very slow mouse movement is lost at higher screen densities (fractions dropped) | From code |
| L13 | Locked aspect ratios drift at the 640×360 minimum size | Desktop unit test |
| L14 | A server command named `SetDpi N` isn't recognised by the DPI buttons | Desktop unit test |
| L15 | After a failed launch the app contacts Moonlight's public connection-test server. Inherited, but worth knowing | From code |

## Inconclusive

- **Freeze under random input:** the library stopped responding once in each of two runs (18,000 random events per run). The emulator was overloaded and Android's own interface was stalling too. No crash.
- **PC host shutting down:** Sunshine quit with "Hang detected" once, 10 seconds after an H1 double connection. It also did so once with no double connection, so the app may not be to blame.
- **Sleep and wake:** the stream survived 2 of 3 times.

---

## Feature matrix

| Area | Result |
|---|---|
| **Pairing:** PIN, OTP, wrong PIN, regenerate, cancel, changed certificate | Pass |
| **Host errors:** 401, 403, 500, 503, offline | Pass, readable (except L5, L6) |
| **Wake-on-LAN** | Pass: button offered, valid packet sent. Actually waking a PC: untested |
| **Adding hosts** | Pass for IP addresses and junk input; fail for port and URL (M13) |
| **Library:** 500 apps, odd names, search, running badge, resume, quit, saved defaults | Pass once loaded (H3) |
| **Session modes:** Desktop, Gaming, windowed, full screen, virtual display on/off | Pass (M5) |
| **Display:** Auto, 1080p, 1440p, 4K, all 6 aspects, 1x and 2x, 60 and 120 Hz requests | Pass |
| **Resolution calculator:** 3,016,800 combinations in desktop unit tests | Pass, except L13 |
| **Shortcuts:** all 6, windowed and full screen | Pass, no stuck keys (M9) |
| **Meta key:** service on/off, both modes, both window types, pointer released | Pass, 19 of 19 |
| **Meta key when the service dies mid-stream** | Untested |
| **Mouse and trackpad:** buttons, wheel, two-finger scroll, sensitivity, release, recapture | Pass (M10, M18) |
| **Controllers:** four at once, plugging and unplugging | Pass. Rumble: untested |
| **Command Island:** scaling, aspect, Ctrl+Alt+Del, Win Key, quit, clipboard | Pass (M4, M15, L7) |
| **Clipboard:** plain, emoji, 1 MB, refused, disabled | Pass (M2) |
| **Deep links:** ID, mode, window, vd, size, return to caller, bad values | Pass (H5, H6, M7) |
| **Settings:** every control saves, survives a restart and resets | Pass; 11 of 11 sampled settings reached the host |
| **Diagnostics and Logs** | Pass; no secrets found |
| **Legacy screens** | Smoke test only; open normally |

## Stress results

| Test | Result |
|---|---|
| 63 connect/disconnect cycles (target 100; the test host crashed) | Pass. Memory 59 to 65 MB, threads and file handles flat |
| 200 random resizes, twice | No crash. Once recovered, once stuck without video (H2) |
| 30 rapid shortcuts | Pass |
| 1000 Hz mouse, shortcut mashing and four controllers | Pass, twice |
| 100 ms delay; 1%, 5%, 10% loss | Pass; warns about a slow connection |
| 5 Mbps limit; 2 to 5 s outages | **Crash** (C1) |
| PC killed mid-stream | Clear end after 1 to 11 s |
| Rotation, density, language, dark mode, low memory, "Don't keep activities", process death | Pass |
| **2-hour soak** | **Not run**, at the owner's request until the app is fixed |

## Performance (emulator; for comparing with later runs only)

| Measure | Result |
|---|---|
| Cold start | 1.6 s and 2.3 s (medians of two runs) |
| Warm start | 0.12 s and 0.18 s |
| Idle library | About 1% of one core, 39 MB |
| Launch to first video | 7.7 s median, mostly the emulated PC and network |
| Streaming at 1080p60 | 29 to 31% of one core, 60 MB |
| Stats overlay cost | Too small to measure |
| Key press to PC | 24 ms median, 132 ms p95, including test overhead |
| Desktop/Gaming switch that changes resolution | 8 to 13 s (docs say about 1 s; needs checking on real hardware) |
| Frames shown | 13 per second of 60: software decoding, says nothing about the app |
| Scrolling 500 apps | 150 ms per frame: software graphics, says nothing about the app |

## Documentation claims

| Claim | Verdict |
|---|---|
| Every stream gets its own window; closing it leaves the library open | True |
| Separate full-screen and windowed scaling; 2x steps down to 1x in small windows | True |
| Shortcuts never leave keys stuck | True |
| Command Island never appears on hover | True |
| Click to recapture, and turning it off | True |
| Running badge, Resume, Quit Active Session | True |
| Meta key rules | True |
| Automatic clipboard sync | True |
| Clipboard sync is "loop-safe" | **False** (M2) |
| Deep links accept an app title, and `fps` | **False** (H6, M7) |
| Scrolling honours Natural Scroll | **False** for a captured trackpad (M10) |
| Stats overlay shows live FPS and decode time | **False** (M9) |
| Any custom server commands appear | **False** beyond five (M15) |
| Controller: launch from the library, use the Command Island | **False** (M3, M4) |
| Changes reconnect in about 1 second | Untestable here; 8 to 13 s on the emulator |
| 120 Hz, zero blur, Snapdragon tuning | Untestable here |

## Check these on your Googlebook

1. During a stream, turn Wi-Fi off for 3 seconds, then on. *Does the app crash? (C1)*
2. Close Artemis fully, then launch a full-screen stream from OdinDeck, ten times. *How many fail? (H1)*
3. After a failure in step 2, check that Vibepollo is still running on the PC.
4. Move the mouse quickly in a game, and compare with another streaming app. *Does it feel short? (M18)*
5. Switch between Desktop and Gaming mode with 2x scaling. *How long until the picture returns?*
6. Snap the library to half the screen. *Does the app grid stay visible? (H7)*
7. Close and open the lid during a stream.
8. Check 120 Hz smoothness, HDR, sound, controller rumble, battery and heat.
9. See whether your PC appears by itself in the host list.

## Untested

Snapdragon decoding, ULL, HDR, 120 Hz, Wi-Fi, battery and heat; real Vibepollo and Windows; the HP trackpad; the arm64 native library; automatic PC discovery; controller rumble; audio quality; the Meta key service stopping mid-stream; and the 2-hour soak.

## Evidence and rerunning

- Screenshots, device logs and host logs are on the `claude/eloquent-cannon-cgi2a4-results` branch, under `runs/<run>/<suite>/`.
- To rerun, list suites from `audit/suites/` in `audit/suite.txt`, one per line, and push.
- Findings that turned out to be faults in the test setup were removed. That includes my early "lost mouse movement" figures, which came from the emulator.

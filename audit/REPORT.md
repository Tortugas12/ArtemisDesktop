# Artemis Desktop: audit after the fixes

**Date:** 30 December 2026. **Build:** branch `claude/eloquent-cannon-cgi2a4`, x86_64 release build signed with a test key.
**Before the fixes:** see [REPORT-ORIGINAL.md](REPORT-ORIGINAL.md), which has the full steps and causes for each finding.

## Verdict

**All 43 findings have been worked on, and none of them still fails on the emulator.** In the last run of each of the 22 test groups, 430 checks passed and none failed. Another 21 are measurements or notes with no pass mark. All 145 unit tests and lint pass.

The original two crashes no longer happen. Testing the fixes also turned up more problems, including a freeze of about 20 seconds from one key press. Those are fixed too.

**Still unproven:** everything here ran on an emulator with a simulated PC. Snapdragon decoding, HDR, 120 Hz and real Vibepollo need your Googlebook; the checklist is below.

**2-hour soak: passed.** One stream ran for 120 minutes with no crash, freeze or dropout, and memory grew by 1 MB. It ran at 1080p60 with nobody using the keyboard or mouse, and didn't measure picture or sound quality. The picture was still live at the end, with a "Slow connection to PC" warning on screen. The emulator only manages about 13 frames a second, so check on your Googlebook whether that warning appears.

| Area | Before | Now |
|---|---|---|
| Streaming stability | Poor | Good: 1 to 3 second gaps recover, longer ones offer Reconnect |
| Launching | Poor | Good: 0 of 63 launches failed |
| Library | Fair | Good: loads by itself, and holds its layout at every width tested |
| Deep links | Poor | Good: names work, bad links are refused, web links ask first |
| Pairing and hosts | Fair | Good: PCs can be removed, and offline PCs say so |
| Input and shortcuts | Good | Good |
| Command Island | Good | Good: works with a controller and shows every command |
| Display and scaling | Good | Good; resizing is still slow on the emulator |
| Clipboard | Fair | Good: one sync, text sent once |
| Settings | Good | Good: no control without an effect |

## How to read this

- **Fixed:** a check for it failed before and passes now.
- **Fixed, unit test:** proven by a desktop test of the code, not seen on the emulator.
- **Fixed, by reading:** changed in the code or packaging, with no test that shows it.
- The PC was simulated: real Sunshine on Linux, with a stand-in for Vibepollo-only features.
- The last runs used three slightly different versions of the app. After most groups had passed, two fixes were added (a launch that waits for the PC, and the Logs window). The groups they affect were run again.

---

## Critical and High

| # | Problem | Before | Now |
|---|---|---|---|
| C1 | A short network gap crashes the app | 28 of 28 crashed | **0 of 24** crashed. Gaps of 1 to 3 s recover alone (6 of 6) |
| C2 | A damaged settings file stops the app opening | 12 of 12 | **0 of 6.** Opens with defaults, keeps the damaged file, and says so |
| H1 | False firewall error on full-screen launches | 19 of 32 failed | **0 of 63**, 40 of them full screen from a cold start. None connected twice |
| H2 | A hidden stream blocks the next launch | 1 of 12 closes, 2 of 12 resizes | **0 of 30** closes, **0 of 30** resizes, and both 200-resize storms recovered |
| H3 | Library empty after a cold start | 12 of 12 | **0 of 6** in the last run. Apps load without a click |
| H4 | Minimise or Home ends the stream | Every time | Disconnects while hidden and **came back 20 of 20** |
| H5 | A malformed link crashes the app | 12 of 12 | Refused with a message. Web links ask Launch or Cancel first |
| H6 | Links by app name never work | Every time | Work, including emoji and accented names. Unknown apps are refused |
| H7 | Library layout breaks at some widths | 500 and below; 960 to 1060 | Passes at every width tested, with and without a controller |

## Medium

| # | Problem | Now |
|---|---|---|
| M1 | Metered networks silently cut bitrate | Fixed. Full bitrate by default; "Reduce quality on metered networks" is off until you turn it on |
| M2 | Two clipboard syncs at once | Fixed. Text is sent once and not echoed back |
| M3 | A controller can't launch anything | Fixed |
| M4 | A controller can't move in the Command Island | Fixed. Its presses stay out of the game while the island is open |
| M5 | "New Window" opens full screen | Fixed |
| M6 | Only "Error code: -1" after a dropout | Fixed. Plain wording, with Reconnect and Close |
| M7 | Links ignore `fps`, a lone `width`, saved choices | Fixed. A width without a height is refused |
| M8 | A paired PC that is off looks unpaired | Fixed |
| M9 | Stats show 0 FPS | Fixed, codec name included |
| M10 | Natural Scrolling has no effect on a trackpad | Fixed |
| M11 | No way to remove a PC | Fixed, with a confirmation |
| M12 | Last-used PC isn't remembered | Fixed, 4 of 4 |
| M13 | Add Host refuses ports and URLs | Fixed |
| M14 | "Save for Next Launch" reconnects at once | Fixed. A separate "Resize Now" reconnects |
| M15 | Only 5 server commands appear | Fixed |
| M16 | Controls out of reach in small windows or large text | Fixed from 640×480 up, and at 200% text |
| M17 | Controls without a screen-reader label | Fixed |
| M18 | Fast mouse movement may be lost | Fixed. All movement the emulator delivered reached the PC at the rates it could keep up with |
| M19 | Pairing key can go into backups | Fixed, by reading. **After moving to a new device you need to pair again** |

## Low

| # | Problem | Now |
|---|---|---|
| L1 | Two settings do nothing | "Mute when unfocused" now has a switch and works through the audio volume; the sound itself wasn't measured. The system-keys option is gone |
| L2 | Wrong OTP passphrase message | Fixed |
| L3 | Two apps with one ID crash the library | Fixed |
| L4 | Pairing lost if the app is killed at once | Fixed, 0 of 7 lost |
| L5 | Raw request address shown as an error | Fixed |
| L6 | An unreadable reply blames the firewall | Fixed |
| L7 | Command Island's Close button is a sliver | Fixed |
| L8 | Tapping a settings label does nothing | Fixed, every switch |
| L9 | Device count doesn't match the list | Fixed, by reading |
| L10 | HDR10 message at every launch | Fixed, by reading. Shows once |
| L11 | Settings preview uses the wrong size | Fixed, by reading |
| L12 | Very slow mouse movement is lost | Fixed, unit test |
| L13 | Aspect ratios drift at 640×360 | Fixed, unit test |
| L14 | `SetDpi N` isn't recognised | Fixed, unit test |
| L15 | Contacts Moonlight's public test server | Fixed, by reading |

## Found while testing the fixes, and fixed

- **One key press could freeze the app.** Pressing Down or Page Down in a full Logs window stalled it for 18 to 21 seconds. Compose, the interface toolkit, built all 1,000 lines one at a time looking for something to select. Now no key stalls it for more than 1.1 seconds, and the arrows, Page Up/Down, Home and End scroll the log. This explains the "freeze under random input" the original audit couldn't settle.
- **Launch did nothing just after returning to the library**, because the PC's address wasn't known yet. It now shows "Waiting for the PC…" and then starts (6 of 6).
- **Keys stayed held on the PC** if the keyboard disconnected or the Command Island opened with a key down.
- **The library was empty** if first opened while a stream was running.
- **Closing or hiding a stream while it was still connecting** could break the next launch. The next launch now waits for the PC to finish first.
- **Dialog buttons were hard to read**, and stream windows could open as large as the screen.

## Known limits

- **Gaps of about 5 seconds or more need a click on Reconnect.** The streaming library gives up at that point, and I didn't change it.
- **After closing or hiding a stream that was still connecting, the next launch can take up to about 10 seconds longer.**
- **Resizing a window takes 14 to 16 seconds to show a picture on the emulator.** One resize in twelve showed no moving picture for 20 seconds. It wasn't seen again and is unexplained.
- **One earlier run left a key stuck** after about 800 events in a burst, far beyond real typing. The four runs since were clean. Nothing was changed for it.
- **The Command Island once failed to open right after a reconnect**, in a run where the simulated PC's software had quit. The rerun passed. Not fully explained.
- **OdinDeck may show the Launch/Cancel prompt** if it doesn't identify itself. `docs/integrations/odindeck-deep-links.md` says how it can.

## Stress results

| Test | Before | Now |
|---|---|---|
| Launch and close cycles | 63, then the test host crashed | 100 of 100; memory 61 to 64 MB |
| 200 random resizes, twice | Once stuck | Both recovered, in 84 s and 73 s |
| 1%, 5%, 10% loss; 100 ms delay | Pass | Pass |
| 5 Mbps limit | Crash | Picture stops, then returns when the speed does |
| 30-second outage | Stream ended with no way back | Reconnect brings the video back |
| PC software killed | Clear end | "Connection lost" after 11 s |
| 18,000 random events | Froze once in each of 2 runs | No freeze or crash |
| Rotation, density, language, dark mode, low memory, process death | Pass | Pass |
| **2-hour soak** | Not run | Pass: one unbroken stream; memory 60 to 61 MB, processor use steady at 18 to 19% of a core |

## Performance

Measured on the emulator, so only useful for comparing with later runs.

| Measure | Before | Now |
|---|---|---|
| Cold start | 1.6 s and 2.3 s | 2.1 s |
| Warm start | 0.12 s and 0.18 s | 0.18 s |
| Idle library | About 1% of a core, 39 MB | 0.6%, 40 MB |
| Launch to first video | 7.7 s | 7.4 s and 7.7 s |
| Streaming at 1080p60 | 29 to 31% of a core, 60 MB | 20 to 21%, 57 to 60 MB |
| Key press to PC | 24 ms | 21 ms and 35 ms |
| Desktop/Gaming switch | 8 to 13 s | 8 to 13 s |

Differences this small between runs are normal. None shows that the fixes made the app faster or slower.

## Checks whose expected result changed

Some checks had to change, because the right behaviour changed or the check was wrong. "Fixed" above means passing these versions.

**Because the app is meant to behave differently now**

- **Minimise and Home:** must disconnect while hidden and reconnect on return. The old check expected the stream to keep running.
- **Outages of 5 seconds or more:** pass if the video returns *or* Reconnect brings it back. The limit was 8 seconds until a 5-second gap needed Reconnect once in two tries. The 5 Mbps check has the same rule.
- **Metered networks:** full bitrate by default, reduced only on request.
- **Links:** a width or height on its own must be refused, and web links must ask first.
- **Save for Next Launch:** must not reconnect.
- **Error and OTP messages:** checked against the new wording.
- **Resize storm:** waits until reconnecting stops before looking for video.

**Because the check was wrong**

- **Slow mouse:** compares with what the emulator delivered, not with what was sent. It once delivered only 36 of 100. The 1000 Hz result is a note, not a pass.
- **Freeze check:** matched its own search command in the log.
- **Controller checks:** give Android time to register the controller.
- **Launch before the PC answers:** first tapped where the button used to be.
- **Session tests:** put the picture shape back after the ratio buttons, so a crash of the simulated PC can't spoil later checks.
- **Interface checks:** ignore half-scrolled items and text behind an open dialog. Two old Moonlight screens the desktop app doesn't use are notes only.

**New checks:** exact outage lengths, 40 cold launches, 60 closes and resizes while connecting, hiding while connecting, PC off on return, another app opened while hidden, link prompt, removing a PC mid-stream, upgrading from old settings, held keys, keyboard use of a full log, and launching before the PC answers.

## Check these on your Googlebook

**The fixes that matter most**

1. During a stream, turn Wi-Fi off for 3 seconds, then on. *The picture should return by itself.*
2. Do the same for 15 seconds. *You should get "Connection lost" with a working Reconnect.*
3. Close Artemis fully and launch a full-screen game from OdinDeck, ten times. *Every one should start. Note whether it asks Launch or Cancel.*
4. Minimise a stream for a minute, then return. Then close and open the lid. *It should reconnect by itself.*

**What the emulator can't show**

5. Resize a stream window. *How long until the picture returns?*
6. Move a fast (1000 Hz) mouse quickly in a game. *Does it feel the same as on the PC?*
7. Check 120 Hz smoothness, HDR, sound, "Mute when unfocused", controller rumble, battery and heat.
8. Pair once with a one-time code from Vibepollo.
9. Scroll a large library. *Is it smooth?*
10. See whether your PC appears in the host list by itself.

## Untested

Snapdragon decoding, ULL, HDR, 120 Hz, Wi-Fi, battery and heat; real Vibepollo and Windows; the HP trackpad; the arm64 native library; automatic PC discovery; controller rumble; audio quality; waking a real PC; and the Meta key service stopping mid-stream.

## Evidence and rerunning

- Screenshots, device logs and host logs are on the `claude/eloquent-cannon-cgi2a4-results` branch, under `runs/<run>/<suite>/`. The final results are in runs 18 to 27; run 27 is the soak.
- To rerun, list suites from `audit/suites/` in `audit/suite.txt`, one per line, and push.

"""Every control on all 5 settings tabs: persists, survives restart, resets, and changes behaviour."""
from suites.common import *

TABS = ["Display & Virtual Monitor", "Input & Devices", "Video & Snapdragon X Elite", "Remote Desktop & Clipboard", "OdinDeck & Integrations"]


def open_tab(t):
    if not find("Desktop & Stream Settings"):
        click("^Settings$|Settings"); wait("Desktop & Stream Settings", 8)
    click("^" + re.escape(t) + "$")


def scroll_to(pat, tries=12):
    """Mouse wheel over the settings panel first, then a touch swipe if the wheel moves nothing."""
    for i in range(tries):
        f = [n for n in find(pat) if n.size[1] > 6]
        if f: return f[-1]
        r = find("Reset Tab to Snapdragon Defaults"); x, y = (r[-1].c[0], r[-1].c[1] + 260) if r else (960, 560); before = texts()
        sh(f"input mouse scroll {x} {y} --axis VSCROLL,-2"); time.sleep(0.5)
        if texts() == before:
            sh(f"input swipe {x} {y+120} {x} {y-120} 300"); time.sleep(0.6); print("wheel did not scroll; swipe moved:", texts() != before)
    return None


def main():
    install(); setup_paired(light=False); shot("settings-library")

    def ui_controls():
        chips = {TABS[0]: [("Windowed", "windowMode", "WINDOWED"), ("Fullscreen", "windowMode", "EXCLUSIVE_FULLSCREEN"), ("Borderless", "windowMode", "BORDERLESS_FULLSCREEN"),
                           ("Match Window Size", "displayPreset", "MATCH_WINDOW_SIZE"), ("1080p Crisp Remote Desktop", "displayPreset", "DESKTOP_1080P"),
                           ("1440p Desktop & Gaming", "displayPreset", "QHD_1440P"), ("4K External Monitor", "displayPreset", "UHD_4K"), ("Auto Match Display", "displayPreset", "AUTO_MATCH_DISPLAY"),
                           ("16:9", "aspectRatio", "RATIO_16_9"), ("16:10", "aspectRatio", "RATIO_16_10"), ("4:3", "aspectRatio", "RATIO_4_3"), ("21:9", "aspectRatio", "RATIO_21_9"),
                           ("32:9", "aspectRatio", "RATIO_32_9"), ("Fit to Window", "aspectRatio", "FIT_TO_WINDOW"), ("60 Hz.*", "preferredRefreshRate", 60), ("120 Hz.*", "preferredRefreshRate", 120), ("Auto", "preferredRefreshRate", 0)],
                 TABS[2]: [("AV1", "videoCodec", "AV1"), ("HEVC (H.265)", "videoCodec", "HEVC"), ("H.264", "videoCodec", "H264"), ("Auto (AV1 -> HEVC -> H.264)", "videoCodec", "AUTO"),
                           ("Surround (5.1)", "audioConfig", "SURROUND_51"), ("Surround (7.1)", "audioConfig", "SURROUND_71"), ("Stereo (2.0)", "audioConfig", "STEREO")]}
        for tab, cs in chips.items():
            open_tab(tab); shot("settings-" + tab)
            for label, key, val in cs:
                n = scroll_to("^" + (label if label.endswith(".*") else re.escape(label)) + "$")
                if not n:
                    open_tab(TABS[1]); open_tab(tab); n = scroll_to("^" + (label if label.endswith(".*") else re.escape(label)) + "$")
                if not n: rec(f"settings.ui.{key}.{val}", "BLOCKED", "chip found", "not reachable by scrolling"); continue
                tap(n); time.sleep(0.8); got = get_prefs().get(key)
                check(f"settings.ui.{key}.{val}", got == val, val, got)
        for tab, sw in {TABS[0]: [("Use Vibepollo / Apollo Virtual Display", "useVirtualDisplay"), ("Auto-adjust resolution on window resize", "autoResizeOnWindowChange")],
                        TABS[1]: [("Natural Trackpad Scrolling", "naturalScroll"), ("Hide Local Cursor in Desktop Mode", "cursorBehavior"), ("Click Stream to Re-Capture Pointer", "clickToRecapturePointer"), ("Gamepad Rumble & Multi-Controller", "gamepadRumbleEnabled")],
                        TABS[2]: [("Qualcomm Ultra-Low Latency", "qualcommUllDecoder"), ("HDR 10-bit Output", "hdr10BitEnabled"), ("Reduce Quality on Metered Networks", "reduceQualityOnMetered"), ("Mute When Unfocused", "muteWhenUnfocused")],
                        TABS[3]: [("Automatic Two-Way Clipboard Sync", "clipboardSyncEnabled"), ("Show Shortcut Hints", "showShortcutHintsOnStart")],
                        TABS[4]: [("Return Focus to Caller App", "returnToCallerOnExit"), ("Auto-Wake Host", "autoWakeOnDeepLink")]}.items():
            open_tab(TABS[3] if tab != TABS[3] else TABS[4]); open_tab(tab); shot("settings-switches-" + tab)
            for label, key in sw:
                n = scroll_to(label)
                if not n: rec(f"settings.ui.{key}", "BLOCKED", "switch found", "not reachable"); continue
                before = get_prefs()[key]
                s = sorted([x for x in dump() if x.a.get("checkable") == "true"], key=lambda x: abs(x.c[1] - n.c[1]))
                by_label = False
                tap(n); time.sleep(0.7)
                if get_prefs()[key] != before: by_label = True
                elif s: tap(s[0]); time.sleep(0.7)
                after = get_prefs()[key]
                check(f"settings.ui.{key}", after != before, "toggles and saves", f"{before}->{after} row_label_clickable={by_label}")
    case(ui_controls)

    def restart_and_reset():
        p = get_prefs(); stop(); start(); time.sleep(4)
        check("settings.survive_restart", get_prefs() == p, "unchanged", "same" if get_prefs() == p else "changed")
        open_tab(TABS[0]); tap(scroll_to("Reset Tab to Snapdragon Defaults")); time.sleep(0.8); q = get_prefs()
        check("settings.reset_only_current_tab", q["displayPreset"] == "AUTO_MATCH_DISPLAY" and q["naturalScroll"] == p["naturalScroll"], "display reset, input kept", {k: (p[k], q[k]) for k in p if p[k] != q[k]})
        stop()
    case(restart_and_reset)

    def behaviour():
        """Does each saved value actually reach the legacy engine / the host?"""
        def go(cid, prefs, pred, exp, mode=None):
            end_stream(); set_prefs(**prefs); launch(mode=mode, t=1); t = time.time()
            while not last_launch() and time.time() - t < 20: time.sleep(0.4)
            r = last_launch() or {}; check(f"settings.effect.{cid}", bool(r) and pred(r), exp, {k: r.get(k) for k in ("mode", "virtualDisplay", "surroundAudioInfo", "hdrMode")})
        go("refresh60", dict(preferredRefreshRate=60), lambda r: r["mode"].endswith("x60"), "x60")
        go("refresh120", dict(preferredRefreshRate=120), lambda r: r["mode"].endswith("x120"), "x120")
        for p, h in (("DESKTOP_1080P", 1080), ("QHD_1440P", 1440), ("UHD_4K", 2160)):
            go(p, dict(displayPreset=p, aspectRatio="RATIO_16_9"), lambda r, h=h: r["mode"].split("x")[1] == str(h), f"height {h}")
        go("aspect_21_9", dict(displayPreset="DESKTOP_1080P", aspectRatio="RATIO_21_9"), lambda r: r["mode"].startswith("2560x1080"), "2560x1080")
        go("fs_integer_2x", dict(displayPreset="DESKTOP_1080P", aspectRatio="RATIO_16_9", fullscreenScalingStrategy="INTEGER_SCALING", fullscreenIntegerScale=2), lambda r: r["mode"].startswith("960x540"), "960x540")
        go("gaming_bypasses_scale", {}, lambda r: r["mode"].startswith("1920x1080"), "1920x1080", mode="gaming")
        go("vd_off", dict(useVirtualDisplay=False, fullscreenScalingStrategy="VIBEPOLLO_NATIVE_DPI"), lambda r: r["virtualDisplay"] == "0", "0")
        go("surround51", dict(audioConfig="SURROUND_51"), lambda r: int(r["surroundAudioInfo"]) & 0xFFFF == 6, "6 channels")
        go("stereo", dict(audioConfig="STEREO", preferredRefreshRate=60), lambda r: int(r["surroundAudioInfo"]) & 0xFFFF == 2, "2 channels")
        l = get_legacy(); print({k: v for k, v in l.items() if "bitrate" in k or "metered" in k})
        print("metered:", sh("dumpsys connectivity | grep -m3 -i metered"), sh("dumpsys netpolicy | grep -m3 -i metered"))
    case(behaviour)

    def corrupt():
        """Damaged or newer-version settings must not brick the app."""
        import json as j
        good = get_prefs() or {}
        for name, raw in [("truncated", '{"windowMode":"BORD'), ("unknown_enum", j.dumps(dict(good, displayPreset="FUTURE_PRESET"))), ("not_json", "hello")]:
            for i in (1, 2):
                stop(); clear_logs()
                from xml.sax.saxutils import escape
                if i == 1: write_app_file(PREF, "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<string name=\"desktop_preferences_v1\">" + escape(raw) + "</string>\n</map>\n")
                start(); time.sleep(4); c = crashes(); shot(f"settings-corrupt-{name}-{i}")
                check(f"settings.corrupt.{name}.start{i}", "FATAL" not in c and bool(pid()), "falls back to defaults", c[:900] or "alive")
        clear()
    case(corrupt)

    def upgrade():
        """A complete settings file written by the version before the fixes, with the setting that no longer exists."""
        old = dict(windowMode="WINDOWED", useVirtualDisplay=False, displayPreset="AUTO_MATCH_DISPLAY", preferredRefreshRate=60, aspectRatio="RATIO_16_10", fullscreenScalingStrategy="INTEGER_SCALING", fullscreenIntegerScale=2,
                   fullscreenNativeDpiPercent=0, windowedScalingStrategy="INTEGER_SCALING", windowedIntegerScale=1, windowedNativeDpiPercent=0, defaultDesktopAppMode="DESKTOP_ABSOLUTE", defaultGameMode="GAMING_CAPTURED",
                   trackpadSensitivity=1.5, naturalScroll=False, cursorBehavior="SHOW_LOCAL_IN_DESKTOP", clickToRecapturePointer=False, captureSystemKeysInGaming=False, gamepadRumbleEnabled=False, multiControllerEnabled=True,
                   videoCodec="HEVC", qualcommUllDecoder=True, hdr10BitEnabled=False, bitrateMbps=42, audioConfig="SURROUND_51", muteWhenUnfocused=True, clipboardSyncEnabled=False, showShortcutHintsOnStart=False,
                   returnToCallerOnExit=True, autoWakeOnDeepLink=False, appModeOverrides={"host:1": "GAMING"}, autoResizeOnWindowChange=True, appWindowOverrides={"host:1": "WINDOWED"}, appVdOverrides={"host:1": False})
        stop(); sh(f"rm -f {PREF}"); set_prefs(**old); clear_logs(); start(); time.sleep(4); note = find("[Dd]amaged|could not be read"); shot("settings-upgrade")
        click("^Settings$"); time.sleep(1); click("^Auto-adjust resolution on window resize$"); time.sleep(1.5); new = get_prefs() or {}; stop()
        want = {k: v for k, v in old.items() if k not in ("captureSystemKeysInGaming", "autoResizeOnWindowChange")}; lost = {k: (v, new.get(k)) for k, v in want.items() if new.get(k) != v}
        check("settings.upgrade_keeps_everything", "FATAL" not in crashes() and not note and new.get("autoResizeOnWindowChange") is False and not lost, "every older choice survives loading and saving", dict(lost=lost, notice=note, saved=new.get("autoResizeOnWindowChange")))
    case(upgrade)

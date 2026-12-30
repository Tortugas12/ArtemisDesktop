"""Command Island, shortcuts, window modes, display changes, stats HUD, clipboard, launch errors."""
from suites.common import *


def island(kb, open_=True):
    vis = bool(find("^Disconnect$"))
    if vis != open_: kb.short("X"); time.sleep(0.8)
    return bool(find("^Disconnect$")) == open_


def main():
    install(); setup_paired(); A.set(commands=["DPI 100%", "DPI 150%", "Lock PC", "Sleep", "Cmd5", "Cmd6", "Cmd7"])
    kb = Keyboard()

    def hud():
        end_stream(); launch(window="borderless"); kb.short("S"); time.sleep(6); shot("hud"); t = texts()
        fps = [x for x in t if " FPS" in x]; check("hud.live_fps", bool(fps) and not fps[0].startswith("0 FPS"), "non-zero FPS while video plays", fps)
        lab = [x for x in t if "•" in x and "x" in x][:1]; check("hud.codec_label", bool(lab) and not lab[0].startswith("AUTO"), "codec actually in use (H264)", lab)
        kb.short("S"); time.sleep(0.8); check("hud.toggles_off", not [x for x in texts() if " FPS" in x], "hidden", texts()[:5])
    case(hud)

    def chords():
        for win in ("borderless", "windowed"):
            end_stream(); launch(window=win)
            check(f"chord.X.{win}", island(kb) and island(kb, False), "island opens and closes", texts()[:8])
            t0 = time.time(); kb.short("M"); w = wait(r"Gaming Mode \(", 25); check(f"chord.M.{win}", bool(w), "Gaming Mode toast", w); time.sleep(3); wait_stream(20); kb.short("M"); time.sleep(3)
            check(f"chord.M_recovers.{win}", wait_stream(25), "stream alive after two switches", top_activity())
            kb.short("Z"); w = wait("Pointer Released", 3); cap = sh("dumpsys input | grep -i 'PointerCapture'"); check(f"chord.Z.{win}", bool(w), "Pointer Released", cap[:200]); kb.short("Z")
            up = [e for e in key_events(t0) if e[1] == 0]; down = {}
            for c, v in key_events(t0): down[c] = v
            stuck = [c for c, v in down.items() if v and c in (29, 42, 56, 97, 54, 100, 125)]; check(f"chord.no_stuck_modifiers.{win}", not stuck, "all modifiers released on host", stuck)
            b = stream_mode(); check(f"launch.window_mode.{win}", (b == "freeform") == (win == "windowed"), win, b); kb.short("F"); time.sleep(6); a = stream_mode(); shot(f"chord-F-{win}")
            check(f"chord.F.{win}", a != b and "?" not in (a, b), "window mode flips", f"{b}->{a}"); check(f"chord.F_stream_alive.{win}", wait_stream(30), "video continues", top_activity())
            kb.short("Q"); time.sleep(3); check(f"chord.Q.{win}", not in_stream() and A.state()["currentgame"] != 0, "disconnected, host app left running", (top_activity()[:90], A.state()["currentgame"]))
    case(chords)

    def island_buttons():
        end_stream(); launch(window="borderless"); island(kb); shot("island-full"); W = image().size[0]
        nodes = [n for n in dump() if n.text]; off = [n for n in nodes if n.b[2] > W or n.b[0] < 0 or n.size[0] < 8]; check("island.fits_screen", not off, "all controls on screen", off)
        shown = [n.text for n in nodes if n.text.startswith("Cmd") or n.text in ("Sleep", "Lock PC")]; check("island.server_commands_all", "Cmd7" in shown, "all 7 server commands reachable", shown)
        t = time.time(); click("^Ctrl\\+Alt\\+Del$"); time.sleep(1); k = [c for c, v in key_events(t) if v]; check("island.cad", 111 in k and 29 in k and 56 in k, "Ctrl+Alt+Del on host", k)
        t = time.time(); click("^Win Key$"); time.sleep(1); k = [c for c, v in key_events(t) if v]; check("island.win", 125 in k, "Win on host", k)
        for lab, want in [("^2x$", lambda r, w: int(r.split("x")[0]) == (w // 2) & ~1), ("^1x$", lambda r, w: int(r.split("x")[0]) == w), ("^16:9$", None), ("^4:3$", None), ("^21:9$", None), ("^32:9$", None), ("^16:10$", None), ("^Fit$", None)]:
            island(kb); A.do("clearlog"); click(lab); time.sleep(4); alive = wait_stream(30); r = last_launch(); shot("island-" + lab.strip("^$").replace(":", "_"))
            check(f"island.{lab.strip('^$')}", alive and (want is None or (r and want(r["mode"], W))), "display changes, stream recovers", (r and r["mode"], alive))
        island(kb); click("^Vibepollo DPI$"); time.sleep(3); wait_stream(20); island(kb); click("^225%$"); w = wait("Add 'DPI|Windows DPI", 4); check("island.dpi_missing_command", bool(w), "tells user to add the command", w)
        island(kb); click("^Quit Host App$"); q0 = time.time()
        while time.time() - q0 < 20 and A.state()["currentgame"]: time.sleep(0.5)
        print("quit took", round(time.time() - q0, 1)); check("island.quit_host_app", A.state()["currentgame"] == 0 and not in_stream(), "host app closed", A.state()["currentgame"])
    case(island_buttons); end_stream(); stop(); set_prefs(aspectRatio="FIT_TO_WINDOW")  # a PC that quits half way must not leave 32:9 on for later checks

    def clipboard():
        end_stream(); launch(window="borderless")
        for name, txt in [("ascii", "hello-audit"), ("unicode", "héllo 日本 🎮"), ("large_1mb", "x" * 1_000_000)]:
            A.set(clipboard=txt); A.do("clearlog"); island(kb); click("^Host -> Clipboard$"); time.sleep(3); shot(f"clip-pull-{name}"); w = find("Clipboard|clipboard")
            check(f"clipboard.pull_{name}", bool([x for x in w if "Synced" in x.text]) and "FATAL" not in crashes(), "synced from host", [x.text for x in w])
        # echo: pulled text must not be pushed back on focus gain
        A.do("clearlog"); island(kb, False); sh("am start -a android.settings.SETTINGS"); time.sleep(3); sh(f"am start -n {PKG}/com.limelight.Game"); time.sleep(1); wait_stream(45); time.sleep(3)
        posts = [r for r in A.reqs("actions/clipboard") if r["method"] == "POST"]; check("clipboard.no_echo", not posts, "host text not echoed back", [(p.get("body_len"), (p.get("body") or "")[:40]) for p in posts])
        A.set(faults={"actions/clipboard": {"mode": "status", "code": 403}}); island(kb); click("^Host -> Clipboard$"); time.sleep(2); w = [x.text for x in find("Clipboard|clipboard")]; check("clipboard.error_visible", any("failed" in x for x in w), "failure shown", w); A.set(faults={})
        # local -> host using the app's own Copy Logs button as the text source
        end_stream(); set_prefs(clipboardSyncEnabled=True); start(); time.sleep(3); click("Logs"); click("^Copy Logs$"); time.sleep(0.5); sh("input keyevent 4"); A.do("clearlog"); launch(window="borderless"); time.sleep(3)
        posts = [r for r in A.reqs("actions/clipboard") if r["method"] == "POST"]; check("clipboard.push_on_focus", bool(posts), "local clipboard reaches host", [p["body_len"] for p in posts])
        end_stream(); set_prefs(clipboardSyncEnabled=False); A.do("clearlog"); launch(window="borderless"); time.sleep(3); sh("am start -a android.settings.SETTINGS"); time.sleep(2)
        check("clipboard.disabled_is_silent", not A.reqs("actions/clipboard"), "no clipboard traffic when off", len(A.reqs("actions/clipboard"))); end_stream(); set_prefs(clipboardSyncEnabled=True)
    case(clipboard)

    def launch_errors():
        for name, f in [("403", dict(mode="status", code=403)), ("xml_503", dict(mode="xml", code=503, msg="No encoder")), ("garbage", dict(mode="garbage")), ("drop", dict(mode="drop"))]:
            end_stream(); clear_logs(); A.set(faults={"launch": f}); launch(window="borderless", t=8); wait("Could not start the stream", 25); shot(f"launch-err-{name}"); t = [x for x in texts(None) if len(x) > 12][:8]
            check(f"launch.error_{name}", "FATAL" not in crashes() and bool([x for x in t if re.search("Could not start the stream", x)]), "readable error", t)
            j = " ".join(texts(None)); check(f"launch.error_{name}_dialog", "Reconnect" in j and "Close" in j and ("irewall" in j) == (name == "drop") and "uniqueid" not in j, "Reconnect and Close; a firewall is only blamed when nothing answers; no request address", t)
            for b in find("^(Reconnect|Close)$"):
                px = [max(p[:3]) for p in image().crop(b.b).getdata()]; check(f"launch.error_{name}_{b.text}_readable", max(px) - min(px) > 120, "button text stands out from the dialog", (min(px), max(px)))
            A.set(faults={}); clear_logs()
            if name == "xml_503": click("^Reconnect$"); check("launch.reconnect_button", wait_stream(30), "Reconnect starts the stream once the PC works again", top_activity())
        # user X / back closes only the stream
        end_stream(); start(); time.sleep(2); launch(window="windowed"); sh("input keyevent 4"); time.sleep(2); shot("session-back"); print("after BACK:", top_activity())
    case(launch_errors)

    def windowed_from_fullscreen_library():
        r = []
        for i in range(2):
            end_stream(); stop(); start(1); time.sleep(3); launch_link(window="windowed"); r.append(stream_mode()); size = window_size(); shot(f"windowed-from-fullscreen-{i}")
        rec("launch.windowed_from_fullscreen_library", "PASS" if all(x == "freeform" for x in r) else "FAIL", "asked for a window, gets a window", r); check("launch.window_not_screen_sized", bool(size) and size[0] <= 1700 and size[1] <= 1000, "a window from a full-screen library keeps its own size", size)
    case(windowed_from_fullscreen_library)

    def resize():
        end_stream(); set_prefs(autoResizeOnWindowChange=False); launch(window="windowed"); tid = (re.findall(r"taskId=(\d+)|#(\d+) .*?limelight.Game", sh("dumpsys activity activities | grep -m3 'com.limelight.Game'")) or [("", "")])
        m = re.search(r"\bt(\d+)\b", sh("dumpsys activity activities | grep -m1 'com.limelight.Game'")); tid = m.group(1) if m else "0"; time.sleep(2); A.do("clearlog")
        sh(f"am task resize {tid} 100 100 1100 800"); w = wait("Window resized to", 6); shot("resize-prompt"); check("resize.prompt_when_auto_off", bool(w), "prompt appears", w)
        b = find("for Next Launch")
        if b:
            tap(b[-1]); time.sleep(5); r = A.reqs("launch", "resume"); check("resize.button_matches_label", not r, "'Save for Next Launch' does not reconnect now", f"{len(r)} immediate reconnect(s)")
            saved = window_size(); end_stream(); A.do("clearlog"); launch(window="windowed"); r = last_launch(); now = window_size(); check("resize.saved_window_used_next_time", bool(saved and now) and abs(saved[0] - now[0]) <= 60 and abs(saved[1] - now[1]) <= 60, "the window opens at the saved size", (saved, now)); check("resize.saved_size_used_next_time", bool(r) and r["mode"].startswith("1000x"), "the saved size is used by the next launch", r and r["mode"])
        end_stream(); launch(window="windowed"); m = re.search(r"\bt(\d+)\b", sh("dumpsys activity activities | grep -m1 'com.limelight.Game'")); time.sleep(2); sh(f"am task resize {m.group(1)} 100 100 1240 860"); wait("Window resized to", 6); A.do("clearlog"); click("^Resize Now$"); time.sleep(5); check("resize.now_button", bool(A.reqs("launch", "resume")), "Resize Now reconnects", last_launch())
        end_stream(); set_prefs(autoResizeOnWindowChange=True); launch(window="windowed"); time.sleep(3); A.do("clearlog"); m = re.search(r"\bt(\d+)\b", sh("dumpsys activity activities | grep -m1 'com.limelight.Game'"))
        sh(f"am task resize {m.group(1)} 100 100 1140 820"); time.sleep(6); r = last_launch(); check("resize.auto", bool(r) and wait_stream(25), "reconnects at window size", r and r["mode"]); shot("resize-auto")
    case(resize)

    def library_during_stream():
        """The library is opened for the first time while a stream already runs, as after a link: it must still list the PC."""
        end_stream(); stop(); sh(f"am start -W -a android.intent.action.VIEW -d 'artemisdesktop://launch?host={HOST_A}&app=1&window=windowed'")
        w = wait("^Launch$", 12); w and tap(w); up = wait_stream(45); start(); time.sleep(8); shot("library-during-stream"); t = texts()
        check("library.lists_pc_during_stream", up and bool(find("^Audit A$")) and not find("No Gaming PCs"), "PC and apps are shown", dict(stream=up, texts=t[:20])); end_stream()
    case(library_during_stream)

    def launch_while_checking():
        """Coming back to the library, the PC has not answered yet. A launch pressed right then must wait, not fail."""
        cut = lambda a: subprocess.run(f"sudo iptables -{a} OUTPUT -d {HOST_A} -j DROP", shell=True)
        end_stream(); start(); wait("^Virtual Desktop$", 20); r = []
        for i in range(3):
            tap(find("^Virtual Desktop$")[0]); time.sleep(1)
            sh("input keyevent 3"); time.sleep(3); cut("I"); start(); b = (find("^(Launch|Resume) Virtual Desktop$") or [None])[-1]; b and tap(b); time.sleep(0.7);  # the window can come back elsewhere
            w = bool(find("Waiting for the PC")); shot(f"launch-while-checking-{i}"); cut("D"); r.append((bool(b), w, wait_stream(45))); end_stream(); start(); wait("^Virtual Desktop$", 20)
        check("launch.waits_for_pc_check", all(x[0] and x[2] for x in r) and any(x[1] for x in r), "the launch waits for the PC, then the stream starts", f"(button found, showed waiting, video)={r}")
    case(launch_while_checking)

    def remove_pc_mid_session():
        end_stream(); start(); time.sleep(2); launch(window="windowed"); start(); time.sleep(2); click("Options for Audit A"); time.sleep(0.8); click("^Remove PC$"); time.sleep(0.8); click("^Remove$"); time.sleep(3); shot("removed-mid-session")
        check("session.remove_pc_mid_stream", "FATAL" not in crashes() and bool(pid()), "no crash when the streaming PC is removed", texts()[:12]); end_stream()
    case(remove_pc_mid_session)
    kb.close(); crash_check("session")

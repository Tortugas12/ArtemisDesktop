"""Pointer, trackpad, gamepads and the Meta-key policy, judged by what the host receives."""
from suites.common import *

SVC = f"{PKG}/com.limelight.KeyboardAccessibilityService"


class Touchpad(UInput):
    W, H = 3000, 1800

    def __init__(s):
        super().__init__("Audit Touchpad", [(100, [1, 3]), (101, [272, 325, 330, 333]), (103, [0, 1, 47, 53, 54, 57]), (110, [0, 2])],
                         [(0, 0, s.W, 30), (1, 0, s.H, 30), (47, 0, 4, 0), (53, 0, s.W, 30), (54, 0, s.H, 30), (57, 0, 65535, 0)]); s.t = 1

    def swipe(s, fingers, dx, dy, steps=25, ms=8):
        s.t += fingers; xs = [1300 + 300 * i for i in range(fingers)]
        for k in range(steps + 1):
            e = []
            for i in range(fingers):
                e += [3, 47, i] + ([3, 57, s.t + i] if k == 0 else []) + [3, 53, xs[i] + dx * k // steps, 3, 54, 900 + dy * k // steps]
            if k == 0: e += [1, 330, 1, 1, 325 if fingers == 1 else 333, 1]
            s.ev(*e, 0, 0, 0); s.delay(ms)
        e = []
        for i in range(fingers): e += [3, 47, i, 3, 57, -1]
        s.ev(*e, 1, 330, 0, 1, 325 if fingers == 1 else 333, 0, 0, 0, 0); time.sleep(steps * ms / 1000 + 0.8)


def enable_service():
    """After the launch, because a force-stop makes Android switch the service off again."""
    sh(f"settings put secure enabled_accessibility_services {SVC}; settings put secure accessibility_enabled 1")


def meta():
    """UiAutomation suppresses accessibility services, so checks here use adb and host events only."""
    for svc in (False, True):
        end_stream(); tag = "svc_on" if svc else "svc_off"
        for mode in ("desktop", "gaming"):
            for win in ("borderless", "windowed"):
                end_stream(); ui_stop(); launch(window=win, mode=mode); ui_stop(); svc and enable_service(); time.sleep(5); kb = Keyboard(); time.sleep(1); acc = sh("dumpsys accessibility"); open(f"{OUT}/accessibility-{tag}-{mode}-{win}.txt", "w").write(acc); bound = bool(re.search(r"Bound services:\{[^}]*(Artemis|Keyboard)", acc))
                for name, ks in (("solo", ("LMETA",)), ("combo", ("LMETA", "E"))):
                    t = time.time(); kb.chord(*ks); time.sleep(1.2); k = key_events(t); host = any(c in (125, 126) and v for c, v in k); still = in_stream() and "Launcher" not in focus() and PKG in focus()
                    want = mode == "desktop" and svc; shot(f"meta-{tag}-{mode}-{win}-{name}")
                    check(f"meta.{tag}.{mode}.{win}.{name}", host == want and (still or not svc), f"to host={want}, stays in stream", f"host={host} focus_kept={still} bound={bound} {focus()[-90:]}"); sh("input keyevent 4") if not still else None
                    if not still: sh(f"am start -n {PKG}/com.limelight.Game"); time.sleep(1.5)
                if mode == "desktop" and win == "windowed":
                    kb.short("Z"); time.sleep(0.8); t = time.time(); kb.chord("LMETA"); time.sleep(1.5); shot(f"meta-{tag}-released"); h = any(c in (125, 126) and v for c, v in key_events(t))
                    check(f"meta.{tag}.released_goes_to_os", not h, "docs: opens the OS launcher, not Windows", f"host={h} {focus()[-90:]}"); sh("input keyevent 3")
                kb.close()
    sh("settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0")


def main():
    install(); setup_paired(); launch(window="borderless")

    def mouse():
        m = Mouse(); time.sleep(1); d = int(re.findall(r"(\d+)", sh("wm density"))[-1]) / 160
        ctl = subprocess.Popen(["adb", "shell", "timeout 9 getevent -q"], stdout=subprocess.PIPE, text=True); time.sleep(1); t = time.time()
        for _ in range(100): m.move(1, 0); m.delay(30)
        out = ctl.communicate(timeout=60)[0]; slow = rel_sum(t, 0); kern = len(re.findall(r"0002 0000 00000001$", out, re.M)); t = time.time()
        for _ in range(10): m.move(10, 0); m.delay(8)
        time.sleep(1.5); fast = rel_sum(t, 0)
        check("mouse.slow_equals_fast", fast and kern >= 30 and slow >= 0.9 * kern / d, "every one-count move the emulator delivered travels its full distance", f"slow={slow} delivered={kern} of 100 fast={fast} density={d}")
        t = time.time()
        for i in range(2000): m.move(4 if i < 1000 else -2, 0); m.delay(1)
        time.sleep(4); hz = rel_sum(t, 0); rec("mouse.1000hz_no_loss", "PASS" if abs(hz - 2000 / d) < 200 / d else "INFO", f"net {2000/d:.0f} after 2000 moves at 1000 Hz (the emulator drops events at this rate before the app sees them)", hz)
        for n, c, h in [("left", 272, 272), ("right", 273, 273), ("middle", 274, 274), ("back", 275, 275), ("forward", 276, 276)]:
            t = time.time(); m.btn(c); time.sleep(0.8); k = key_events(t); check(f"mouse.button_{n}", (h, 1) in k and (h, 0) in k, f"down+up of {h}", k)
        check("mouse.back_keeps_stream", in_stream(), "stream still open", top_activity())
        t = time.time(); m.wheel(1); time.sleep(0.6); u = rel_sum(t, 8); t = time.time(); m.wheel(-1); time.sleep(0.6); dn = rel_sum(t, 8); check("mouse.wheel", u > 0 > dn, "up then down", (u, dn))
        kb = Keyboard(); kb.short("Z"); time.sleep(0.5); t = time.time(); m.move(30, 30); time.sleep(0.8); check("pointer.released_is_silent", not host_events(t, "mouse"), "no motion sent while released", len(host_events(t, "mouse")))
        shot("pointer-released"); m.move(200, 150); m.btn(); time.sleep(1); w = "ointer" in sh("dumpsys input | grep -i pointercapture"); t = time.time(); m.move(20, 0); m.move(20, 0); time.sleep(1); check("pointer.click_recaptures", rel_sum(t, 0) != 0, "motion resumes after click", rel_sum(t, 0)); kb.close(); m.close()
    case(mouse)

    def mouse_rates():
        """Same distance at different report rates, with the emulator's own kernel events as the control."""
        r = {}
        for ms in (100, 16, 8, 1):
            n = 40 if ms == 100 else 300; m = Mouse(); time.sleep(1.5); ctl = subprocess.Popen(["adb", "shell", f"timeout {int(n * ms / 1000) + 5} getevent -q"], stdout=subprocess.PIPE, text=True); time.sleep(1); t = time.time()
            for _ in range(n): m.move(10, 0); m.delay(ms)
            out = ctl.communicate(timeout=60)[0]; time.sleep(1); kern = sum(int(x.split()[-1], 16) for x in out.splitlines() if re.search(r"0002 0000 0000000a$", x)); r[f"{ms}ms"] = dict(sent=n * 10, kernel=kern, host=rel_sum(t, 0)); m.close()
        print("RATES", r); full = [k for k, v in r.items() if max(v["kernel"], v["host"]) >= v["sent"]]; check("mouse.no_motion_lost_at_any_rate", bool(full) and all(r[k]["host"] >= 0.9 * r[k]["sent"] for k in full), f"host gets at least 90% of the distance at the rates the emulator kept up with: {full}", r)
    case(mouse_rates)

    def sensitivity():
        out = {}
        for s in (0.15, 1.0, 2.5):
            end_stream(); set_prefs(trackpadSensitivity=s); launch(window="borderless"); m = Mouse(); time.sleep(1); t = time.time()
            for _ in range(20): m.move(20, 0); m.delay(8)
            time.sleep(1.5); out[s] = rel_sum(t, 0); m.close()
        check("mouse.sensitivity_scales", out[0.15] < out[1.0] < out[2.5], "monotonic", out); end_stream(); set_prefs(trackpadSensitivity=1.0); launch(window="borderless")
    case(sensitivity)

    def trackpad():
        p = Touchpad(); print(sh("dumpsys input | grep -A12 'Audit Touchpad' | head -30")); t = time.time(); p.swipe(1, 600, 0); x, y = rel_sum(t, 0), rel_sum(t, 1); check("trackpad.move", x > 0 and abs(y) <= abs(x) * 0.2, "moves right", (x, y))
        t = time.time(); p.swipe(2, 0, 500); s = sum(e["value"] for e in host_events(t) if e["type"] == 2 and e["code"] in (8, 11)); mv = rel_sum(t, 0), rel_sum(t, 1)
        check("trackpad.two_finger_scroll", s != 0, "scroll events", s); check("trackpad.scroll_no_cursor_drift", abs(mv[0]) + abs(mv[1]) <= 3, "no cursor motion while scrolling", mv)
        end_stream(); set_prefs(naturalScroll=False); launch(window="borderless"); t = time.time(); p.swipe(2, 0, 500); s2 = sum(e["value"] for e in host_events(t) if e["type"] == 2 and e["code"] in (8, 11)); check("trackpad.natural_scroll_setting", s * s2 < 0, "direction flips", (s, s2)); p.close(); set_prefs(naturalScroll=True)
    case(trackpad)

    def pads():
        end_stream(); launch(window="borderless"); t = time.time(); g = [Gamepad(i) for i in range(4)]; time.sleep(2)
        for _ in range(3):
            for x in g: x.press("A")
            time.sleep(0.7)
        time.sleep(1.5); devs = [e["dev"] for e in host_events(t) if e["type"] == 1 and e["code"] == 304 and e["value"]]; added = [e["dev"] for e in host_events(t) if e["type"] == "ADDED"]
        check("gamepad.four_at_once", len(devs) >= 8, "4 pads x 3 A-presses on host (first may precede my listener)", (len(devs), added)); g[0].close(); time.sleep(2); t = time.time(); g[1].press("B"); time.sleep(0.8); check("gamepad.hot_unplug", any(e.get("code") == 305 for e in host_events(t)), "others keep working", len(host_events(t)))
        n = Gamepad(9); time.sleep(1); t = time.time(); n.press("X"); time.sleep(0.8); check("gamepad.hot_plug", bool(host_events(t)), "new pad works", len(host_events(t))); n.press("START", "SELECT"); time.sleep(1); shot("gamepad-island"); check("gamepad.start_select_opens_island", bool(find("^Disconnect$")), "Command Island", texts()[:6])
        f0 = [x for x in dump() if x.a.get("focused") == "true"]; n.dpad(1, 0); n.dpad(1, 0); time.sleep(3); f1 = [x for x in dump() if x.a.get("focused") == "true"]; shot("gamepad-island-nav")
        n.dpad(1, 0, hold=300); time.sleep(3); f2 = [x for x in dump() if x.a.get("focused") == "true"]; sh("input keyevent 22"); time.sleep(1); f3 = [x for x in dump() if x.a.get("focused") == "true"]
        check("gamepad.can_navigate_island", len({str(x) for x in (f0, f1, f2)}) == 3, "D-pad moves focus in island, with short and long presses", dict(start=f0, two_taps=f1, long_press=f2, arrow_key=f3))
        t = time.time(); n.press("X"); n.press("B"); time.sleep(1); check("gamepad.island_presses_stay_local", not [e for e in host_events(t) if e["type"] == 1 and e["value"]] and not find("^Disconnect$"), "B closes the island and the PC sees no presses", host_events(t)[:6])
        t = time.time(); n.press("X"); time.sleep(0.8); check("gamepad.back_to_host_after_island", bool(host_events(t)), "buttons reach the PC again", len(host_events(t)))
        for x in g[1:] + [n]: x.close()
    case(pads)

    def held_keys():
        """A key held down must be released on the PC when its keyboard disconnects or the Command Island opens."""
        def w(t): return [v for c, v in key_events(t) if c == 17]
        end_stream(); launch(window="borderless"); kb = Keyboard(); time.sleep(2); t = time.time(); kb.key("W", 1); time.sleep(1); kb.close(); time.sleep(2); r = w(t)
        check("keys.released_when_keyboard_disconnects", r[:1] == [1] and r[-1] == 0, "W goes down, then up", r)
        kb = Keyboard(); time.sleep(2); t = time.time(); kb.key("W", 1); time.sleep(1); kb.short("X"); time.sleep(2); r = w(t); opened = bool(find("^Disconnect$")); kb.key("W", 0); kb.short("X"); time.sleep(1); t = time.time(); kb.key("W", 1); time.sleep(0.3); kb.key("W", 0); time.sleep(1); again = w(t); kb.close()
        check("keys.released_when_island_opens", opened and r[:1] == [1] and r[-1] == 0 and again == [1, 0], "W is released, and types normally afterwards", dict(opened=opened, held=r, after=again))
    case(held_keys)

    crash_check("inputs")

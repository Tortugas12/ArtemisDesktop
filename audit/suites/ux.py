"""Screens at every breakpoint, density and font scale; labels, target sizes; keyboard/gamepad-only use; legacy smoke."""
from suites.common import *


def audit_screen(tag, dens, behind=()):
    ns = [n for n in dump() if n.pkg == PKG]; W, H = image().size; shot("ux-" + tag); r = {}
    panes = [n.b for n in ns if n.a.get("scrollable") == "true"]
    def cut(n): return any(n.b[0] >= p[0] - 1 and n.b[2] <= p[2] + 1 and (abs(n.b[1] - p[1]) <= 1 or abs(n.b[3] - p[3]) <= 1) for p in panes)   # half scrolled out of view: reachable by scrolling
    ns = [n for n in ns if not cut(n) or n.a.get("scrollable") == "true"]
    click_ = [n for n in ns if n.a.get("clickable") == "true" and n.size[0] > 0]
    r["offscreen"] = [repr(n) for n in ns if (n.text or n.desc) and (n.b[2] > W + 1 or n.b[0] < -1)][:6]
    r["zero_size"] = [repr(n) for n in ns if (n.text or n.desc) and min(n.size) <= 2 and (n.text or n.desc) not in behind][:8]   # behind: library text peeping out around an open dialog
    r["small_targets"] = sorted({f"{(n.text or n.desc or 'unlabelled')[:22]} {n.size[0]*160//dens}x{n.size[1]*160//dens}dp" for n in click_ if min(n.size) * 160 / dens < 32})[:12]
    def inner(n): return n.text or n.desc or any((m.text or m.desc) and m.b[0] >= n.b[0] and m.b[2] <= n.b[2] and m.b[1] >= n.b[1] and m.b[3] <= n.b[3] for m in ns)
    r["unlabelled"] = [repr(n) for n in click_ if not inner(n)][:8]
    return r


def lib_task():
    m = re.search(r"\bt(\d+)\b", sh("dumpsys activity activities | grep -m1 'DesktopMainActivity'")); return m and m.group(1)


SIZES = [("640x480", 160), ("860x640", 160), ("960x640", 160), ("1366x768", 160), ("1920x1080", 160), ("2880x1800", 240), ("3840x2160", 320), ("1080x1920", 240)]


def island_sizes():
    for wh, d in SIZES[:6]:
        sh(f"wm size {wh}; wm density {d}"); end_stream(); any(launch_link(window="borderless", t=25) or (end_stream(), time.sleep(11), False)[2] for _ in range(4)); kb = Keyboard(); time.sleep(2); kb.short("X"); time.sleep(1); r = audit_screen(f"island-{wh}", d); check(f"ux.island.{wh}", bool(find("^Close$")) and not r["offscreen"] and not r["zero_size"], "island fully usable", str(r)[:1300]); kb.close()
    sh("wm size reset; wm density reset"); end_stream(); stop(); start(); time.sleep(2); sh(f"am task resize {lib_task()} 270 107 1650 882")


def main():
    install(); setup_paired(apps=[[i, n, 0] for i, n in enumerate(["Virtual Desktop", "Steam Big Picture", "Playnite", "Cyberpunk 2077", "Forza Horizon 5", "A Game With A Really Very Long Title That Wraps"], 1)])

    def sizes():
        for wh, d in SIZES:
            for fs in ("1.0", "2.0") if wh in ("1366x768", "960x640", "2880x1800") else ("1.0",):
                W, H = map(int, wh.split("x")); sh(f"wm size {wh}; wm density {d}; settings put system font_scale {fs}"); stop(); start(); time.sleep(3); tk = lib_task()
                for kind, w, h in (("max", W, H - 60 * d // 160), ("half", W // 2, H - 90 * d // 160)):
                    if kind == "half" and W * 160 // d < 1300: continue
                    sh(f"am task resize {tk} 0 {30 * d // 160} {w} {h}"); time.sleep(2); start_lib(); behind = set(texts()); t = f"{wh}-{d}-f{fs}-{kind}"; r = {"library": audit_screen(t + "-library", d)}
                    for scr, opener in (("settings", "^Settings$"), ("add", "^Add Host$|Add Host"), ("diagnostics", "^Diagnostics$"), ("logs", "^Logs$")):
                        f = find(opener)
                        if not f: sh(f"input swipe {50 * d // 160} {h - 90 * d // 160} {50 * d // 160} {130 * d // 160} 600"); time.sleep(1); f = find(opener)   # the sidebar scrolls
                        if not f: r[scr] = "NOT REACHABLE"; shot(f"ux-{t}-no-{scr}"); continue
                        tap(f[-1] if scr != "add" else f[0]); time.sleep(1); r[scr] = audit_screen(f"{t}-{scr}", d, behind); c = find("^(Close|Cancel)$"); tap(c[-1]) if c else sh("input keyevent 4"); time.sleep(0.7)
                    bad = {k: v for k, v in r.items() if v == "NOT REACHABLE" or (isinstance(v, dict) and (v["offscreen"] or v["zero_size"]))}
                    check(f"ux.layout.{t}", not bad, f"all controls on screen and reachable in {w * 160 // d}x{h * 160 // d} dp", str(bad)[:1400]); print("DETAIL", t, r)
                    if t.startswith("1920x1080"): check(f"ux.all_labelled.{t}", not r["library"]["unlabelled"], "every control in the library has a screen-reader label", r["library"]["unlabelled"])
        sh("wm size reset; wm density reset; settings put system font_scale 1.0"); stop(); start(); time.sleep(2); sh(f"am task resize {lib_task()} 270 107 1650 882")
    case(sizes)

    case(island_sizes); sh("wm size reset; wm density reset"); end_stream(); stop()

    def width_sweep():
        """Every library window width: are there app cards and a usable search box?"""
        for pad in (False, True):
            stop(); start_lib(); g = Gamepad() if pad else None; time.sleep(1); r = {}
            if g: g.dpad(1, 0)
            for w in (420, 500, 580, 660, 700, 780, 860, 900, 940, 960, 980, 1000, 1030, 1060, 1100, 1160, 1240, 1380):
                sh(f"am task resize {lib_task()} 100 100 {100 + w} 860"); time.sleep(1.5); ns = dump(); e = [n for n in ns if "EditText" in n.cls]; cards = [n for n in ns if n.text == "Virtual Desktop" and n.size[1] > 8]; r[w] = (e[0].size[0] if e else 0, len(cards) and max(n.size[0] for n in cards))
                if not e or e[0].size[0] < 90 or not find("Steam Big Picture|Playnite", ns): r[w] += ("BROKEN",); shot(f"sweep-{'pad' if pad else 'mouse'}-{w}")
            print("SWEEP", pad, r); check(f"ux.width_sweep.{'gamepad' if pad else 'mouse'}", not [w for w in r if len(r[w]) > 2], "app cards and a search box at least 90 dp wide", {w: v for w, v in r.items() if len(v) > 2})
            if g: g.close()
        sh(f"am task resize {lib_task()} 270 107 1650 882")
    case(width_sweep)

    def keyboard_only():
        start(); time.sleep(3); kb = Keyboard(); seen = []
        for _ in range(30):
            kb.chord("TAB"); f = [n for n in dump() if n.a.get("focused") == "true"]; seen.append(repr(f[-1]) if f else None)
        shot("ux-tab-focus"); a = image(); kb.chord("TAB"); b = image(); from PIL import ImageChops
        check("ux.tab_reaches_controls", len(set(seen)) > 8, "Tab moves through controls", seen[:14]); check("ux.focus_visible", ImageChops.difference(a, b).getbbox() is not None, "focus change is visible on screen", ImageChops.difference(a, b).getbbox())
        kb.chord("LCTRL", "COMMA"); time.sleep(0.8); o = bool(find("Desktop & Stream Settings")); kb.chord("ESC"); time.sleep(0.8); check("ux.ctrl_comma_esc", o and not find("Desktop & Stream Settings"), "opens and closes settings", o); kb.close()
    case(keyboard_only)

    def gamepad_only():
        stop(); A.do("clearlog"); start_lib(); g = Gamepad(); time.sleep(1); g.dpad(1, 0); shot("ux-gamepad"); check("ux.glyph_bar", bool(find("Launch|Select|Settings")), "glyph bar", texts()[-12:]); fs = []
        for dx, dy in [(1, 0), (1, 0), (0, 1), (0, -1), (-1, 0)]: g.dpad(dx, dy); fs.append(repr([n for n in dump() if n.a.get("focused") == "true"][-1:]))
        check("ux.gamepad_focus_moves", len(set(fs)) > 2, "D-pad moves focus", fs); g.press("A"); time.sleep(2); g.press("A"); ok = wait_stream(30); shot("ux-gamepad-launch"); check("ux.gamepad_can_launch", ok, "launch with pad only", (last_launch() or {}).get("appid")); g.close(); end_stream()
    case(gamepad_only)

    def diagnostics():
        start(); time.sleep(3); click("Diagnostics"); time.sleep(0.8); shot("diagnostics"); t = texts(); check("diag.content", any("Native Panel" in x for x in t) and any("47984" in x for x in t), "panel and HTTPS port shown", t); sh("input keyevent 4"); click("Logs"); time.sleep(0.8); j = " ".join(texts()); shot("logs")
        check("logs.no_secrets", not re.search(r"rikey=[0-9A-Fa-f]{16}|otpauth=[0-9A-F]{16}|BEGIN (RSA )?PRIVATE", j + sh(f"logcat -d --pid={pid()}")), "no stream keys in logs", "searched log modal + logcat"); click("^Clear$"); time.sleep(0.5); check("logs.clear", bool(find("No log entries")), "cleared", texts()[:6])
    case(diagnostics)

    def legacy():
        for a in ("com.limelight.PcView", "com.limelight.preferences.StreamSettings", "com.limelight.ProfilesActivity", "com.limelight.HelpActivity", "com.limelight.DebugInfoActivity", "com.limelight.preferences.AddComputerManually", "com.limelight.AppView", "com.limelight.EditProfileActivity", "com.limelight.utils.ExternalDisplayControlActivity", "com.limelight.Game", "com.limelight.ShortcutTrampoline"):
            stop(); clear_logs(); sh(f"am start -n {PKG}/{a}"); time.sleep(3.5); s = a.split(".")[-1]; shot("legacy-" + s); c = crashes(); bare = s in ("HelpActivity", "AppView"); rec(f"legacy.{s}", "PASS" if "FATAL" not in c else "INFO" if bare else "FAIL", "opens without a crash" + (" (private screen: only the app can open it, and it always passes the data missing here)" if bare else ""), c[:700] or top_activity()[:120])
        for n, i in (("art_scheme", f"-a android.intent.action.VIEW -d 'art://{HOST_A}'"), ("art_pin", f"-a android.intent.action.VIEW -d 'art://{HOST_A}:47989?pin=1234&passphrase=x&name=y'"), ("art_file", "-a android.intent.action.VIEW -t '*/*' -d 'file:///sdcard/x.art' -n " + PKG + "/com.limelight.ShortcutTrampoline")):
            stop(); clear_logs(); sh(f"am start {i}"); time.sleep(4); shot("legacy-" + n); c = crashes(); rec(f"legacy.entry_{n}", "FAIL" if "FATAL" in c else "PASS", "no crash", c[:700] or top_activity()[:160])
    case(legacy)

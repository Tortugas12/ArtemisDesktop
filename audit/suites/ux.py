"""Screens at every breakpoint, density and font scale; labels, target sizes; keyboard/gamepad-only use; legacy smoke."""
from suites.common import *


def audit_screen(tag, dens):
    ns = [n for n in dump() if n.pkg == PKG]; W, H = image().size; shot("ux-" + tag); r = {}
    click_ = [n for n in ns if n.a.get("clickable") == "true" and n.size[0] > 0]
    r["offscreen"] = [repr(n) for n in ns if (n.text or n.desc) and (n.b[2] > W + 1 or n.b[0] < -1)][:6]
    r["zero_size"] = [repr(n) for n in ns if (n.text or n.desc) and min(n.size) <= 2][:8]
    r["small_targets"] = sorted({f"{(n.text or n.desc or 'unlabelled')[:22]} {n.size[0]*160//dens}x{n.size[1]*160//dens}dp" for n in click_ if min(n.size) * 160 / dens < 32})[:12]
    def inner(n): return n.text or n.desc or any((m.text or m.desc) and m.b[0] >= n.b[0] and m.b[2] <= n.b[2] and m.b[1] >= n.b[1] and m.b[3] <= n.b[3] for m in ns)
    r["unlabelled"] = [repr(n) for n in click_ if not inner(n)][:8]
    return r


def main():
    install(); setup_paired(apps=[[i, n, 0] for i, n in enumerate(["Virtual Desktop", "Steam Big Picture", "Playnite", "Cyberpunk 2077", "Forza Horizon 5", "A Game With A Really Very Long Title That Wraps"], 1)])
    SIZES = [("640x480", 160), ("860x640", 160), ("960x640", 160), ("1366x768", 160), ("1920x1080", 160), ("2880x1800", 240), ("3840x2160", 320), ("1080x1920", 240)]

    def sizes():
        for wh, d in SIZES:
            for fs in ("1.0", "2.0") if wh in ("1366x768", "960x640", "2880x1800") else ("1.0",):
                sh(f"wm size {wh}; wm density {d}; settings put system font_scale {fs}"); t = f"{wh}-{d}-f{fs}"; stop(); start(); t0 = time.time(); early = bool(wait("No Matching Apps", 3)); w = wait("Virtual Desktop|Open Desktop", 15); rec(f"ux.library_loads.{t}", "PASS" if w else "FAIL", "apps appear", f"{time.time() - t0:.1f}s, said 'No Matching Apps' first: {early}"); time.sleep(1); r = {"library": audit_screen(t + "-library", d)}
                for scr, opener, closer in (("settings", "Settings", None), ("add", "^Add Host$|Add Host", None), ("diagnostics", "Diagnostics", None), ("logs", "^Logs$|Logs", None)):
                    f = find(opener)
                    if not f: r[scr] = "NOT REACHABLE"; shot(f"ux-{t}-no-{scr}"); continue
                    tap(f[-1] if scr != "add" else f[0]); time.sleep(1); r[scr] = audit_screen(f"{t}-{scr}", d); sh("input keyevent 4"); time.sleep(0.7)
                bad = {k: v for k, v in r.items() if v == "NOT REACHABLE" or (isinstance(v, dict) and (v["offscreen"] or v["zero_size"]))}
                check(f"ux.layout.{t}", not bad, "all controls on screen and reachable", str(bad)[:1400]); print("DETAIL", t, r)
        sh("wm size reset; wm density reset; settings put system font_scale 1.0")
    case(sizes)

    def island_sizes():
        for wh, d in SIZES[:6]:
            sh(f"wm size {wh}; wm density {d}"); end_stream(); launch(window="borderless", t=25); kb = Keyboard(); kb.short("X"); time.sleep(1); r = audit_screen(f"island-{wh}", d); check(f"ux.island.{wh}", bool(find("^Close$")) and not r["offscreen"] and not r["zero_size"], "island fully usable", str(r)[:1300]); kb.close()
        sh("wm size reset; wm density reset"); end_stream()
    case(island_sizes)

    def keyboard_only():
        start(); time.sleep(3); kb = Keyboard(); seen = []
        for _ in range(30):
            kb.chord("TAB"); f = [n for n in dump() if n.a.get("focused") == "true"]; seen.append(repr(f[-1]) if f else None)
        shot("ux-tab-focus"); a = image(); kb.chord("TAB"); b = image(); from PIL import ImageChops
        check("ux.tab_reaches_controls", len(set(seen)) > 8, "Tab moves through controls", seen[:14]); check("ux.focus_visible", ImageChops.difference(a, b).getbbox() is not None, "focus change is visible on screen", ImageChops.difference(a, b).getbbox())
        kb.chord("LCTRL", "COMMA"); time.sleep(0.8); o = bool(find("Desktop & Stream Settings")); kb.chord("ESC"); time.sleep(0.8); check("ux.ctrl_comma_esc", o and not find("Desktop & Stream Settings"), "opens and closes settings", o); kb.close()
    case(keyboard_only)

    def gamepad_only():
        stop(); A.do("clearlog"); start(); time.sleep(3); g = Gamepad(); time.sleep(1); g.dpad(1, 0); shot("ux-gamepad"); check("ux.glyph_bar", bool(find("Launch|Select|Settings")), "glyph bar", texts()[-12:]); fs = []
        for dx, dy in [(1, 0), (1, 0), (0, 1), (0, -1), (-1, 0)]: g.dpad(dx, dy); fs.append(repr([n for n in dump() if n.a.get("focused") == "true"][-1:]))
        check("ux.gamepad_focus_moves", len(set(fs)) > 2, "D-pad moves focus", fs); g.press("A"); time.sleep(2); g.press("A"); ok = wait_stream(30); shot("ux-gamepad-launch"); check("ux.gamepad_can_launch", ok, "launch with pad only", (last_launch() or {}).get("appid")); g.close(); end_stream()
    case(gamepad_only)

    def diagnostics():
        start(); time.sleep(3); click("Diagnostics"); time.sleep(0.8); shot("diagnostics"); t = texts(); check("diag.content", any("Native Panel" in x for x in t) and any("47984" in x for x in t), "panel and HTTPS port shown", t); sh("input keyevent 4"); click("Logs"); time.sleep(0.8); j = " ".join(texts()); shot("logs")
        check("logs.no_secrets", not re.search(r"rikey=[0-9A-Fa-f]{16}|otpauth=[0-9A-F]{16}|BEGIN (RSA )?PRIVATE", j + sh(f"logcat -d --pid={pid()}")), "no stream keys in logs", "searched log modal + logcat"); click("^Clear$"); time.sleep(0.5); check("logs.clear", bool(find("No log entries")), "cleared", texts()[:6])
    case(diagnostics)

    def legacy():
        for a in ("com.limelight.PcView", "com.limelight.preferences.StreamSettings", "com.limelight.ProfilesActivity", "com.limelight.HelpActivity", "com.limelight.DebugInfoActivity", "com.limelight.preferences.AddComputerManually", "com.limelight.AppView", "com.limelight.EditProfileActivity", "com.limelight.utils.ExternalDisplayControlActivity", "com.limelight.Game", "com.limelight.ShortcutTrampoline"):
            stop(); clear_logs(); sh(f"am start -n {PKG}/{a}"); time.sleep(3.5); s = a.split(".")[-1]; shot("legacy-" + s); c = crashes(); check(f"legacy.{s}", "FATAL" not in c, "opens without a crash", c[:700] or top_activity()[:120])
        for n, i in (("art_scheme", f"-a android.intent.action.VIEW -d 'art://{HOST_A}'"), ("art_pin", f"-a android.intent.action.VIEW -d 'art://{HOST_A}:47989?pin=1234&passphrase=x&name=y'"), ("art_file", "-a android.intent.action.VIEW -t '*/*' -d 'file:///sdcard/x.art' -n " + PKG + "/com.limelight.ShortcutTrampoline")):
            stop(); clear_logs(); sh(f"am start {i}"); time.sleep(4); shot("legacy-" + n); c = crashes(); rec(f"legacy.entry_{n}", "FAIL" if "FATAL" in c else "PASS", "no crash", c[:700] or top_activity()[:160])
    case(legacy)

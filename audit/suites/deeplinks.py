"""Every parameter and invalid value of the OdinDeck launch contract."""
from suites.common import *
from urllib.parse import quote


def fire(uri): return sh("am start -W -a android.intent.action.VIEW -d '%s'" % uri)


def L(q): return f"artemisdesktop://launch?host={HOST_A}&{q}"


def main():
    install(); setup_paired(apps=[[1, "Virtual Desktop", 0], [2, "Steam Big Picture", 1], [7, "Ünïcode & Friends", 0]], light=False)
    stop()

    def bad_links():
        for name, uri, needs_msg in [
            ("bad_percent_host", "artemisdesktop://launch?host=%", 1), ("bad_percent_hex", "artemisdesktop://launch?host=%zz&app=a", 1),
            ("no_host", "artemisdesktop://launch?app=a", 1), ("no_app", f"artemisdesktop://launch?host={HOST_A}", 1),
            ("bad_mode", L("app=2&mode=zzz"), 1), ("bad_window", L("app=2&window=tiny"), 1), ("bad_vd", L("app=2&vd=maybe"), 1),
            ("bad_width", L("app=2&width=1&height=1"), 1), ("width_only", L("app=2&width=1280"), 1), ("height_only", L("app=2&height=720"), 1), ("bad_fps", L("app=2&fps=9999"), 1)]:
            for start_kind in ("cold", "warm"):
                stop(); clear_logs()
                if start_kind == "warm": start(); time.sleep(2)
                fire(uri); time.sleep(2.5)
                crash = "FATAL EXCEPTION" in crashes()
                check(f"deeplink.{name}.{start_kind}", not crash and not in_stream(), "message shown, no crash, no stream",
                      crashes()[:900] if crash else "handled")
                if crash: shot(f"deeplink-{name}-{start_kind}")
    case(bad_links)

    def params():
        # name, query, predicate on the launch request the host received
        W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
        for name, q, exp, ok in [
            ("app_by_name", "app=Virtual%20Desktop", "appid=1", lambda r: r["appid"] == "1"),
            ("app_by_id", "app=2", "appid=2", lambda r: r["appid"] == "2"),
            ("app_unicode", "app=" + quote("Ünïcode & Friends"), "appid=7", lambda r: r["appid"] == "7"),
            ("vd_true", "app=1&vd=true", "virtualDisplay=1", lambda r: r["virtualDisplay"] == "1"),
            ("vd_false", "app=1&vd=false", "virtualDisplay=0", lambda r: r["virtualDisplay"] == "0"),
            ("size", "app=1&width=1280&height=720", "mode 1280x720", lambda r: r["mode"].startswith("1280x720x")),
            ("fps60", "app=1&width=1280&height=720&fps=60", "mode ends x60", lambda r: r["mode"].endswith("x60")),
            ("fps30", "app=1&width=1280&height=720&fps=30", "mode ends x30", lambda r: r["mode"].endswith("x30"))]:
            end_stream(); fire(L(q)); t = time.time()
            while not last_launch() and time.time() - t < 20: time.sleep(0.5)
            r = last_launch()
            check(f"deeplink.param.{name}", bool(r) and ok(r), exp, {k: r.get(k) for k in ("appid", "mode", "virtualDisplay")} if r else "no launch request")
        for w in ("windowed", "borderless", "fullscreen"):
            end_stream(); fire(L(f"app=1&window={w}")); wait_stream(30); shot(f"deeplink-window-{w}")
            o = sh("dumpsys activity activities | grep -E '^ *\\* Task.*artemis.desktop.stream'"); m = re.search(r"mode=(\w+)", o)
            mode = m.group(1) if m else "?" + o[:200]
            check(f"deeplink.window.{w}", ("freeform" in mode) == (w == "windowed"), w, mode)
            if w == "windowed": z = window_size(); check("deeplink.window_not_screen_sized", bool(z) and z[0] <= 1700 and z[1] <= 1000, "a window from a link keeps its own size", z)
    case(params)

    def per_app_defaults():
        end_stream(); uid = A.state()["uid"]
        set_prefs(useVirtualDisplay=True, windowMode="BORDERLESS_FULLSCREEN", appVdOverrides={f"{uid}:1": False}, appWindowOverrides={f"{uid}:1": "WINDOWED"},
                  appModeOverrides={f"{uid}:1": "GAMING"})
        fire(L("app=1")); wait_stream(45); r = last_launch()
        check("deeplink.honours_saved_virtual_display", bool(r) and r["virtualDisplay"] == "0", "saved per-app VD=off applied", r and r["virtualDisplay"])
        shot("deeplink-per-app"); end_stream(); set_prefs(appVdOverrides={}, appWindowOverrides={}, appModeOverrides={})
    case(per_app_defaults)

    def unknown_targets():
        for name, uri in [("unknown_app", L("app=Nope")), ("unknown_host", "artemisdesktop://launch?host=192.168.77.99&app=1"), ("unknown_app_id", L("app=424242"))]:
            end_stream(); clear_logs(); fire(uri); time.sleep(3); msg = re.findall(r"detect toast:\[(.*?)\]", sh("logcat -d -s uidumper")); time.sleep(9); shot(f"deeplink-{name}")
            r = last_launch()
            check(f"deeplink.{name}", "FATAL" not in crashes() and not (r and r.get("appid") in ("0", "424242")), "clear error, nothing launched", dict(sent=r and r.get("appid"), toast=msg, ui=texts(None)[:12]))
    case(unknown_targets)

    def prompt():
        web = " --eu android.intent.extra.REFERRER https://example.com"
        for name, extra, answer in (("from_web_cancel", web, "^Cancel$"), ("from_web_launch", web, "^Launch$"), ("browsable_back", " -c android.intent.category.BROWSABLE", None)):
            end_stream(); stop(); clear_logs(); sh(f"am start -a android.intent.action.VIEW -d '{L('app=1')}'" + extra); w = wait("Start a stream", 15); time.sleep(3); shot(f"deeplink-prompt-{name}"); t = texts(None)[:8]; early = last_launch()
            if answer: click(answer)
            else: sh("input keyevent 4")
            time.sleep(12); r = last_launch(); want = name == "from_web_launch"
            check(f"deeplink.prompt.{name}", bool(w) and not early and bool(r) == want and "FATAL" not in crashes(), "asks first; starts only after Launch", dict(prompt=t, before_answer=bool(early), started=bool(r)))
    case(prompt)

    def return_pkg():
        for pref in (True, False):
            end_stream(); sh("am force-stop com.android.settings"); set_prefs(returnToCallerOnExit=pref)
            launch_link(extra="&returnPackage=com.android.settings", window="borderless"); kb = Keyboard(); time.sleep(2); kb.short("Q"); time.sleep(4); kb.close()
            top = top_activity(); shot(f"deeplink-return-{pref}")
            check(f"deeplink.return_to_caller.{pref}", ("com.android.settings" in top) == pref, f"settings focused={pref}", top)
    case(return_pkg)
    crash_check("deeplink.end")

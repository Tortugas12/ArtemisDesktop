"""Host management, pairing, library and HTTP-error handling."""
from suites.common import *


def open_add():
    n = find("^Add Host$") or find("Add Host|Add host"); tap(n[-1]); time.sleep(0.8)


def main():
    install()

    def add_inputs():
        clear(); grant(); A.do("reset"); start(); wait("Add Host", 25); shot("hosts-empty")
        for name, txt, good in [("ip", HOST_A, 1), ("ip_port", HOST_A + ":47989", 1), ("url", "http://" + HOST_A, 1), ("spaces", "%s" + HOST_A + "%s", 1),
                                ("junk", "@@@", 0), ("closed", "192.168.77.99", 0), ("ipv6", "[fe80::1]", 0)]:
            clear(); grant(); start(); wait("Add Host", 25); open_add()
            f = [x for x in dump() if "EditText" in x.cls]; tap(f[-1]); time.sleep(0.3); sh(f"input text '{txt}'"); time.sleep(0.3)
            t = time.time(); tap(find("^Add Host$")[-1]); w = wait("Needs Pairing|Could not reach|Failed adding|Enter a valid", 45); dt = time.time() - t; shot(f"hosts-add-{name}")
            check(f"hosts.add.{name}", bool(w) and ("Needs Pairing" in w.text) == bool(good), "host added" if good else "clear error", f"{w and w.text} after {dt:.1f}s; {[x for x in texts() if 'each' in x or 'ailed' in x]}")
        crash_check("hosts.add")
    case(add_inputs)

    def pairing():
        clear(); grant(); start(); wait("Add Host", 25); add_host(HOST_A); click("^Pair Now$", 20); shot("pair-pin")
        pair_pin(A, good=False); w = wait("Incorrect PIN|Pairing failed", 15); check("pair.wrong_pin", bool(w) and "Incorrect" in w.text, "Incorrect PIN message", w)
        p1 = wait(r"^\d{4}$", 5).text; click("Generate New PIN"); time.sleep(1); p2 = wait(r"^\d{4}$", 5).text
        check("pair.regenerate", p1 != p2, "new PIN", f"{p1}->{p2}")
        time.sleep(2); w = find("Incorrect PIN|Pairing error|Pairing failed"); check("pair.regenerate_clears_error", not w, "old error cleared", w)
        click("^Vibepollo / Apollo OTP$"); time.sleep(1.5); shot("pair-otp"); w = find("Pairing error|Pairing failed"); check("pair.switch_to_otp_clean", not w, "no stray error after switching", w)
        A.set(otp="4321", passphrase="secret"); ed = [x for x in dump() if "EditText" in x.cls]
        for pw, ok in (("wrong", 0), ("secret", 1)):
            for i, v in enumerate(("4321", pw)):
                ed = [x for x in dump() if "EditText" in x.cls][-2:]; tap(ed[i]); sh("input keyevent 123 " + "67 " * 12); sh(f"input text {v}"); time.sleep(0.4)
            click("Pair with OTP|Retry OTP"); w = wait("Virtual Desktop" if ok else "Pairing was refused", 25); shot(f"pair-otp-{pw}")
            check(f"pair.otp_{pw}", bool(w) and A.state()["paired"] == bool(ok), "paired" if ok else "refused with OTP-specific message", w)
        # cancel mid-pair, then pair again
        clear(); grant(); A.do("reset"); start(); wait("Add Host", 25); add_host(HOST_A); click("^Pair Now$", 20); wait(r"^\d{4}$", 8); click("^Cancel$"); time.sleep(1)
        check("pair.cancel_closes", not find("Pair with"), "dialog closed", texts()[:12]); click("^Pair Now$"); time.sleep(1); pair_pin(A)
        check("pair.after_cancel", bool(wait("Virtual Desktop", 25)), "pairs after a cancel", texts()[:20])
        A.do("newcert"); A.set(paired=False); time.sleep(12); shot("pair-newcert"); w = find("Needs Pairing")
        check("pair.changed_certificate", bool(w), "asks to pair again", texts()[:20])
        crash_check("pair")
    case(pairing)

    def multi_host():
        setup_paired(); add_host(HOST_B); time.sleep(3); shot("hosts-two"); t = texts()
        check("hosts.two_listed", any("Audit A" in x for x in t) and any("Audit B" in x for x in t), "both hosts in rail", t[:20])
        g = Gamepad(); time.sleep(4); g.press("R1"); time.sleep(1.5); s0 = bool(find("Audit B Needs Pairing")); g.press("R1"); time.sleep(1.5); a = bool(find("Audit B Needs Pairing")); g.press("L1"); time.sleep(1.5); b = bool(find("Audit B Needs Pairing")); shot("hosts-gamepad")
        check("hosts.gamepad_cycle", s0 != a and a != b, "R1/L1 switches host", (s0, a, b)); g.close()
        B.do("stop"); time.sleep(15); n = find("Audit B"); tap(n[0]); time.sleep(2); shot("hosts-offline"); t = texts()
        check("hosts.unpaired_offline_state", any("Offline" in x for x in t), "offline shown for unreachable unpaired host", t[:20]); B.do("start")
        h = find("^Audit B$")[0]; sh(f"input swipe {h.c[0]} {h.c[1]} {h.c[0]} {h.c[1]} 900"); time.sleep(1); shot("hosts-remove-menu"); by_press = bool(find("^Remove PC$")); sh("input keyevent 4"); time.sleep(0.6)
        click("^Options for Audit B$"); time.sleep(0.8); by_menu = bool(find("^Remove PC$")); B.do("stop"); click("^Remove PC$"); w = wait("^Remove Audit B", 5); shot("hosts-remove-confirm"); click("^Cancel$"); time.sleep(1); kept = bool(find("^Audit B$"))
        click("^Options for Audit B$"); click("^Remove PC$"); wait("^Remove Audit B", 5); click("^Remove$"); time.sleep(2); gone = not find("Audit B"); stop(); start(); time.sleep(8); still = not find("Audit B"); shot("hosts-removed"); B.do("start")
        check("hosts.can_remove", by_press and by_menu and bool(w) and kept and gone and still and bool(find("^Audit A$")), "long-press and menu, asks first, stays removed", dict(press=by_press, menu=by_menu, asked=bool(w), kept_on_cancel=kept, gone=gone, gone_after_restart=still))

        for i in range(4):
            stop(); start(); wait("Audit A", 15); tap(find("^Audit A$")[0]); time.sleep(3); stop(); start(); time.sleep(5); w = bool(find("^Virtual Desktop$")); rec(f"hosts.last_selected_remembered.{i}", "PASS" if w else "FAIL", "reopens on the host used last (A, paired)", [x for x in texts() if "Audit" in x])
    case(multi_host)

    def pair_then_kill():
        for i, d in enumerate((0, 0, 0, 1, 1, 5, 5)):
            A.do("reset"); clear(); grant(); start(); wait("Add Host", 25); add_host(HOST_A); click("^Pair Now$", 20); pair_pin(A); ok = bool(wait("^Virtual Desktop$", 25)); time.sleep(d); stop(); start(); time.sleep(6); w = not find("Needs Pairing|Tap to Pair")
            check(f"pair.kill_right_after.{d}s.{i}", ok and w, "still paired after the app is killed", (ok, texts()[:12]))
    case(pair_then_kill)

    def cold_start():
        setup_paired()
        for i in range(6):
            stop(); start(); w = wait("^Virtual Desktop$", 20); t = texts()[:24]; shot(f"library-cold-{i}"); h = find("^Audit A$"); h and tap(h[0]); a = bool(wait("^Virtual Desktop$", 8))
            check(f"library.cold_start_loads.{i}", bool(w), "apps of the paired host appear by themselves", f"within 20 s={bool(w)}, after clicking the host={a}, shown={t}")
    case(cold_start)

    def libraries():
        setup_paired()
        for name, apps in [("none", []), ("one", [[1, "Solo", 0]]), ("n500", [[i, f"Game {i:03d}", 0] for i in range(1, 501)]),
                           ("odd", [[1, "Same", 0], [2, "Same", 0], [3, "L" + "ong " * 60, 0], [4, "日本語ゲーム 🎮 العربية", 0], [5, "<b>&amp;", 0]]), ("dup_id", [[9, "First", 0], [9, "Second", 0]])]:
            A.set(apps=apps, currentgame=0); stop(); clear_logs(); start_lib(); time.sleep(4); c = crashes(); shot(f"library-{name}")
            check(f"library.{name}", "FATAL" not in c and bool(pid()), "renders", c[:900] or texts()[:14])
        A.set(apps=[[i, f"Game {i:03d}", 0] for i in range(1, 501)]); stop(); start_lib(); wait("Game 001", 15)
        kb = Keyboard(); kb.chord("LCTRL", "F"); sh("input text 437"); time.sleep(1); t = texts(); shot("library-search")
        check("library.ctrl_f_search", any("Game 437" in x for x in t) and not any("Game 001" == x for x in t), "only Game 437", t[:20])
        sh("input text zzz"); time.sleep(0.8); shot("library-search-none"); check("library.no_match_state", bool(find("No Matching Apps")), "empty state", texts()[:12]); kb.close()
    case(libraries)

    def running():
        A.set(apps=[[1, "Virtual Desktop", 0], [2, "Test Game", 0]], currentgame=2); stop(); start_lib(); time.sleep(4); shot("library-running"); t = texts()
        check("library.running_badge", any("unning" in x or "Resume" in x for x in t), "Running badge", t[:30])
        q = find("Quit Active Session|^Quit$")
        if q: tap(q[-1]); time.sleep(3)
        check("library.quit_session", A.state()["currentgame"] == 0 and not find("Resume"), "host app quit, badge gone", (A.state()["currentgame"], texts()[:20]))
        A.set(currentgame=2, faults={"cancel_foreign": True}); time.sleep(5); q = find("Quit Active Session|^Quit$")
        if q: tap(q[-1]); time.sleep(3)
        shot("library-quit-foreign"); w = find("owned by another client"); check("library.quit_foreign_599", bool(w), "owned-by-another-client message", w or texts()[:20])
        A.set(currentgame=0, faults={}); wait("^Dismiss$|Close", 1)
        for code in (401, 403, 404, 500, 503):
            for m in ("status", "xml"):
                A.set(faults={"applist": {"mode": m, "code": code}}); click("^Refresh$"); time.sleep(2); w = [x for x in texts() if re.search("denied|error|not found|failed|Unable|HTTP", x)]; shot(f"library-err-{m}-{code}")
                check(f"library.applist_{m}_{code}", bool(w), "readable error", w or texts()[:14]); A.set(faults={})
                for d in find("^Dismiss$"): tap(d)
        for m in ("garbage", "drop"):
            A.set(faults={"applist": {"mode": m}}); clear_logs(); click("^Refresh$"); time.sleep(3); check(f"library.applist_{m}", "FATAL" not in crashes(), "no crash", texts()[:14]); A.set(faults={})
    case(running)

    def inspector():
        end_stream(); A.set(apps=[[1, "Virtual Desktop", 0], [2, "Test Game", 0]], faults={}); start_lib(); wait("Test Game", 15); click("^Test Game$"); time.sleep(0.6); shot("inspector"); t = texts(); print(t)
        n = find("Save as default"); before = get_prefs()["appVdOverrides"]
        if n: tap(n[-1]); time.sleep(0.8)
        shot("inspector-saved"); check("inspector.save_defaults", get_prefs()["appVdOverrides"] != before, "per-app defaults saved", get_prefs()["appVdOverrides"])
        n = find("^Launch|Start Stream|Launch "); print("launch nodes", n)
        if n: tap(n[-1])
        ok = wait_stream(40); check("inspector.launch", ok, "stream starts", last_launch() and last_launch()["appid"]); shot("inspector-launched")
    case(inspector)

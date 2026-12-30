"""Shared stress tests; the CI matrix runs them as separate jobs through the stress_* modules."""
from suites.common import *
from suites.perf import pss, cpu


def slope(cid, samples, keys, limit):
    a, b = samples[len(samples) // 5], samples[-1]; grow = {k: b[k] - a[k] for k in keys}
    check(cid, all(grow[k] <= limit[k] for k in keys), f"growth after warm-up within {limit}", f"{grow} first={a} last={b} n={len(samples)}"); print("SAMPLES", samples)


def tid(): m = re.search(r"\bt(\d+)\b", sh("dumpsys activity activities | grep -m1 'com.limelight.Game'")); return m and m.group(1)


def churn():
    s, bad = [], 0; kb = Keyboard(); p0 = None
    for i in range(100):
        ok = launch(window="borderless", t=20); bad += not ok; kb.short("Q"); time.sleep(1); p0 = p0 or pid()
        if i % 5 == 4: sh(f"kill -10 {pid()}"); time.sleep(1); s.append(pss())
        if pid() != p0: rec("stress.churn_process", "FAIL", "same process throughout", f"died at cycle {i}"); p0 = pid()
    check("stress.churn_100", bad == 0, "100/100 connects", f"{bad} failed"); slope("stress.churn_leak", s, ("pss_mb", "threads", "fds", "views"), dict(pss_mb=60, threads=8, fds=30, views=2)); kb.close(); crash_check("stress.churn")


def resize():
    import random
    rnd = random.Random(7); launch(window="windowed"); s = [pss()]; t = tid()
    for i in range(200):
        w, h = rnd.randrange(400, 1500), rnd.randrange(300, 900); sh(f"am task resize {t} 40 40 {40+w} {40+h}"); time.sleep(rnd.choice((0.05, 0.2, 0.7, 1.5)))
        if i % 20 == 19: s.append(pss())
    # Android queues the resizes and can still be applying them minutes later: wait until reconnects have stopped for 15 s
    t0 = time.time(); n, since = -1, time.time()
    while time.time() - t0 < 240 and time.time() - since < 15:
        c = len(A.reqs("launch", "resume")); since = since if c == n else time.time(); n = c; time.sleep(1)
    settled = time.time() - since >= 15; shot("stress-resize")
    check("stress.resize_200", settled and wait_stream(30), "reconnects stop once Android has applied all resizes, and video runs", f"settled={settled} after {time.time() - t0:.0f}s {top_activity()[:150]}"); slope("stress.resize_leak", s, ("pss_mb", "threads", "fds"), dict(pss_mb=80, threads=10, fds=40)); kb = Keyboard()
    for i in range(30): kb.short(rnd.choice("FMZXS")); time.sleep(rnd.choice((0, 0.3, 1.2)))
    time.sleep(8); shot("stress-toggles"); check("stress.toggle_storm", in_stream() and wait_stream(30), "video running after 30 rapid toggles", (top_activity(), texts()[:8])); kb.close(); crash_check("stress.resize")


def flood():
    launch(window="borderless"); m = Mouse(); g = [Gamepad(i) for i in range(4)]; kb = Keyboard(); time.sleep(1); c0 = cpu(5); t = time.time()
    for i in range(60000 // 5):
        m.ev(2, 0, 3 if i % 2 else -3, 2, 1, 2 if i % 2 else -2, 0, 0, 0); m.delay(1)
        if i % 50 == 0: g[i // 50 % 4].ev(1, 304, i // 200 % 2, 0, 0, 0)
    c1 = cpu(8); n = len(host_events(t)); check("stress.input_1000hz", wait_stream(20), "stream survives", f"host events={n} cpu {c0}->{c1}%")
    for _ in range(200): kb.key("A", 1); kb.key("S", 1); kb.key("A", 0); kb.key("S", 0)
    time.sleep(3); d = {}
    for c, v in key_events(t): d[c] = v
    check("stress.no_stuck_keys", not [c for c, v in d.items() if v and c < 256], "all keys released", [c for c, v in d.items() if v and c < 256]); [x.close() for x in g + [m, kb]]; crash_check("stress.flood")


def stalls():
    """Short video gaps: a 2 s network drop, or the host pausing for 2 s (UAC prompt, GPU driver reset, Wi-Fi roam)."""
    def net(on): subprocess.run(f"sudo iptables -{'I' if on else 'D'} OUTPUT -o lo -s {HOST_A} -p udp -j DROP", shell=True)
    def host(on): subprocess.run(f"sudo pkill -{'STOP' if on else 'CONT'} -x sunshine", shell=True)
    for kind, f in (("net", net), ("host", host)):
        n = fired = 0; tries = 12
        for i in range(tries):
            if not in_stream(): end_stream(); launch(window="borderless", t=30)
            clear_logs(); f(True); time.sleep(2.2); f(False); time.sleep(5); c = crashes(); n += "buffer is inaccessible" in c; fired += "Decoder watchdog" in sh("logcat -d -s com.limelight.LimeLog")
            if "FATAL" in c: shot(f"stall-{kind}-{i}-crash"); end_stream()
        check(f"stall.{kind}_2s", n == 0, "picture resumes", f"app crashed {n} of {tries}; watchdog fired in {fired}")


def host_crashes(): return len(open(f"{OUT}/host-crashes.txt").readlines()) if os.path.exists(f"{OUT}/host-crashes.txt") else 0


def fullscreen_launch():
    """How often does a plain launch connect twice, or fail? Nothing touches the window."""
    for win, cold, n in (("borderless", True, 40), ("borderless", False, 8), ("windowed", True, 8), ("windowed", False, 8)):
        if True:
            r = []
            for i in range(n):
                if cold or i == 0: end_stream(); time.sleep(11)
                else: k = Keyboard(); time.sleep(2); k.short("Q"); time.sleep(4); k.close(); A.set(currentgame=0); A.do("clearlog")
                clear_logs(); h0 = host_crashes(); ok = launch_once(window=win, t=20)
                if host_crashes() != h0: print("host crashed, launch not counted"); time.sleep(8); continue
                q = [x["q"].get("mode") for x in A.reqs("launch", "resume")]; r.append((ok, q, bool(find("Connection Error"))))
            two = sum(len(x[1]) > 1 for x in r); err = sum(x[2] for x in r); check(f"launch.{win}_{'cold' if cold else 'warm'}", not two and not err, "one connection, no error", f"connected twice {two}/{len(r)}, ended in an error {err}/{len(r)}: {r}")


def cancel_connecting():
    """Close or resize the stream window while it is still connecting, then launch again. Each try starts from a fresh process."""
    def sess(): x = open(f"{OUT}/sunshine.log", errors="replace").read(); return x.count("CLIENT CONNECTED") - x.count("CLIENT DISCONNECTED")
    for how, tries in (("close", 30), ("resize", 30), ("control", 6)):
        bad = left = 0; note = []
        for i in range(tries):
            end_stream(); stop(); A.set(currentgame=0); time.sleep(12); base = sess(); start(); wait("^Virtual Desktop$", 20); clear_logs(); launch_link(window="windowed", t=0); t = time.time()
            while "Starting RTSP handshake" not in sh("logcat -d -s moonlight-common-c") and time.time() - t < 20: time.sleep(0.05)
            if how == "close": sh("input keyevent 4") if i % 2 else sh(f"am stack remove {tid()}")
            elif how == "resize": sh(f"am task resize {tid()} 40 40 {900 + 40 * i} 700"); time.sleep(0.8); sh(f"am task resize {tid()} 40 40 1200 {700 + 20 * i}")
            time.sleep(8); gone = not in_stream(); orphan = how == "close" and gone and sess() > base; left += orphan
            if how == "close": launch_link(window="windowed", t=0)
            ok = wait_stream(40); bad += not ok; note.append((gone, orphan, ok)); shot(f"cancel-{how}-{i}")
        rec(f"cancel.{how}", "PASS" if not bad and not left else "FAIL", "next launch shows video; nothing left running", f"no video {bad}/{tries}, stream left running {left}/{tries} (closed, orphan, video)={note}")


def reconnect_works():
    """The streaming library gives up after several seconds without data. Then the app must offer a Reconnect that works."""
    b = find("^Reconnect$|^RECONNECT$")
    if not b: return False
    tap(b[0]); return wait_stream(30)


def network():
    def tc(x): subprocess.run("sudo tc qdisc del dev lo root 2>/dev/null; " + (f"sudo tc qdisc add dev lo root handle 1: prio bands 4 priomap 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0; sudo tc qdisc add dev lo parent 1:4 handle 40: netem {x}; sudo tc filter add dev lo parent 1: protocol ip u32 match ip src {HOST_A}/32 flowid 1:4" if x else ""), shell=True)
    for name, x in [("lat100", "delay 100ms 20ms"), ("loss1", "loss 1%"), ("loss5", "loss 5%"), ("loss10", "loss 10%"), ("bw5m", "rate 5mbit"), ("outage5", "loss 100%"), ("outage30", "loss 100%")]:
        end_stream(); tc(None); ok = launch(window="borderless", t=25); clear_logs(); tc(x); time.sleep(5 if name == "outage5" else 30 if name == "outage30" else 12)
        during = [t for t in texts(None) if len(t) > 8][:6]; shot(f"net-{name}-during"); alive = in_stream() and wait_stream(4); tc(None); time.sleep(6); after = in_stream() and wait_stream(15); shot(f"net-{name}-after"); c = "FATAL" in crashes()
        want = after or (name in ("bw5m", "outage5", "outage30") and reconnect_works()); check(f"net.{name}", ok and not c and want, "recovers, or ends with a clear message", f"during={alive} after={after} msg={during} now={texts(None)[:6]}")
    end_stream(); launch(window="borderless"); subprocess.run("sudo pkill -9 -x sunshine", shell=True); t = time.time(); w = wait("rror|terminated|onnection", 45); shot("net-host-killed"); check("net.host_killed", bool(w) or not in_stream(), "tells the user", f"{time.time()-t:.0f}s {w} {texts(None)[:6]}"); crash_check("net")


def outages():
    """Exact outage lengths: nothing slow runs between cutting and restoring the network."""
    cut = lambda a: subprocess.run(f"sudo iptables -{a} OUTPUT -s {HOST_A} -j DROP; sudo iptables -{a} OUTPUT -d {HOST_A} -j DROP", shell=True)
    for sec in (1, 2, 3, 5, 8, 12):
        r = []
        for i in range(2):
            end_stream(); ok = launch(window="borderless", t=25); clear_logs(); t = time.time(); cut("I"); time.sleep(sec); cut("D"); took = round(time.time() - t, 1); time.sleep(8); c = "buffer is inaccessible" in crashes(); back = in_stream() and wait_stream(10); r.append((took, "crash" if c else "video back" if back else "Reconnect worked" if sec >= 5 and reconnect_works() else (texts(None)[-4:]))) if ok else r.append("launch failed"); shot(f"outage-{sec}-{i}")
        rec(f"net.exact_outage_{sec}s", "PASS" if all(x[1] in ("video back", "Reconnect worked") for x in r) else "FAIL", "video comes back" + (", or the Reconnect button brings it back" if sec >= 5 else ""), r)


def lifecycle():
    for name, cmd in [("sleep_wake", "input keyevent 223; sleep 3; input keyevent 224; wm dismiss-keyguard"), ("density", "wm density 240; sleep 2; wm density reset"), ("locale", f"cmd locale set-app-locales {PKG} --locales de; sleep 2; cmd locale set-app-locales {PKG} --locales en"), ("rotate", "wm user-rotation lock 1; sleep 3; wm user-rotation lock 0"), ("night", "cmd uimode night no; sleep 2; cmd uimode night yes"), ("home_and_back", f"input keyevent 3; sleep 3; am start -n {PKG}/com.limelight.Game"), ("low_memory", f"am send-trim-memory {PKG} RUNNING_CRITICAL")]:
        end_stream(); clear_logs(); launch(window="borderless", t=25); sh(cmd); time.sleep(4); alive = in_stream() and wait_stream(12); shot(f"life-{name}"); c = "FATAL" in crashes(); (check if name not in ("home_and_back", "sleep_wake") else lambda i, o, e, a: rec(i, "FAIL" if c else "INFO", e, a))(f"life.{name}", alive and not c, "stream survives or resumes", f"alive={alive} {top_activity()[:110]}")
    end_stream(); start(); time.sleep(2); click("Settings"); sh("input keyevent 3"); time.sleep(1); sh(f"am kill {PKG}"); start(); time.sleep(4); check("life.process_death_library", "FATAL" not in crashes() and bool(find("Virtual Desktop|Desktop & Stream Settings|Audit A")), "library or the open settings panel restores", texts()[:12]); stop(); sh("settings put global always_finish_activities 1"); ok = launch(window="windowed", t=25); shot("life-dka"); check("life.dont_keep_activities", ok, "stream works", top_activity()[:110]); sh("settings put global always_finish_activities 0")


def minimise():
    """Hide the stream (Minimise or Home), then come back. It should reconnect by itself, with the PC told to stop in between."""
    open_again = lambda t: sh(f"am task focus {t}") + sh(f"am start -n {PKG}/com.limelight.Game")
    for how in ("minimise", "home"):
        r = []
        for i in range(10):
            end_stream(); ok = launch(window="windowed" if i % 2 else "borderless", t=30); t = tid(); before = stream_mode()
            if how == "minimise":
                if not i % 2: k = Keyboard(); time.sleep(2); k.short("F"); time.sleep(12); k.close(); wait_stream(15)
                n = find("^Minimize Artemis Desktop$"); n and tap(n[0])
            else: sh("input keyevent 3")
            time.sleep(5); hidden = not in_stream(); kept = bool(tid()); shot(f"{how}-{i}-hidden"); open_again(t); back = wait_stream(25); shot(f"{how}-{i}-back"); r.append((ok, hidden, kept, back, before, stream_mode()))
        rec(f"life.{how}", "PASS" if all(x[3] for x in r) and all(x[1] for x in r) else "FAIL", "hidden, then video again within 25 s", f"(launched, hidden, window kept, video back, size before, size after)={r}")
    r = []
    for i in range(3):  # hide while still connecting
        end_stream(); time.sleep(8); clear_logs(); launch_link(window="windowed", t=0); t0 = time.time()
        while "Starting RTSP handshake" not in sh("logcat -d -s moonlight-common-c") and time.time() - t0 < 20: time.sleep(0.05)
        t = tid(); sh("input keyevent 3"); time.sleep(6); open_again(t); r.append(wait_stream(30))
    check("life.hide_while_connecting", all(r), "reconnects on return", r)
    r = []
    for i in range(3):  # launch another app from the library while one stream is hidden
        end_stream(); launch(app="Desktop", window="windowed", t=30); sh("input keyevent 3"); time.sleep(4); clear_logs(); A.do("clearlog"); launch_link(app="Virtual Desktop", window="windowed", extra="&width=1000&height=700&fps=30", t=0); v = wait_stream(35); q = (A.reqs("launch", "resume") or [{"q": {}}])[0]["q"]; r.append((v, q.get("appid"), app_id("Virtual Desktop"), q.get("mode"))); shot(f"hidden-then-other-{i}")
    check("life.other_app_while_hidden", all(x[0] and str(x[1]) == str(x[2]) and x[3] == "1000x700x30" for x in r), "the new app opens at the size and rate its link asked for", r)
    end_stream(); launch(window="windowed", t=30); t = tid(); sh("input keyevent 3"); time.sleep(3); subprocess.run(f"sudo iptables -I OUTPUT -d {HOST_A} -j DROP", shell=True); open_again(t); time.sleep(25); msg = texts(None)[:8]; shot("return-host-off"); subprocess.run(f"sudo iptables -D OUTPUT -d {HOST_A} -j DROP", shell=True)
    check("life.host_off_on_return", "FATAL" not in crashes() and (bool(find("rror|onnect|ffline|tarting")) or not in_stream()), "says what is wrong, no crash", msg); crash_check("life")


def monkey():
    for seed in (11, 22, 33):
        end_stream(); clear_logs(); start(); time.sleep(2); o = sh(f"monkey -p {PKG} -s {seed} --throttle 40 --pct-syskeys 0 --pct-appswitch 3 --monitor-native-crashes 6000", timeout=600); c = crashes(); check(f"monkey.library.{seed}", "CRASH" not in o and "ANR" not in o and "NOT RESPONDING" not in o and not sh(f"logcat -d | grep 'ANR i[n] {PKG}'").strip() and "FATAL" not in c, "6000 random events, no crash/ANR", (re.findall(r"// CRASH.*|// Short Msg.*|// Long Msg.*|NOT RESPONDING.*|Events injected.*", o) or o[-300:], o[-500:] if "injected: 6000" not in o else "", c[:900])); shot(f"monkey-{seed}")


def logs_during_stream():
    """A stream writes 30 to 100 log lines a second here. With the Logs window open and being scrolled, the app must keep responding."""
    start(); wait("^Logs$", 15); r = []
    for i in range(2):
        end_stream(); up = launch(window="windowed"); start(); time.sleep(3); b = find("^Logs$")[-1].c; sh(f"input tap {b[0]} {b[1]}"); time.sleep(8); shot(f"logs-open-{i}"); clear_logs(); W, H = image().size; t = time.time()
        while time.time() - t < 60: sh(f"input swipe {W // 2} {H * 6 // 10} {W // 2} {H * 4 // 10} 200"); sh(f"input swipe {W // 2} {H * 4 // 10} {W // 2} {H * 6 // 10} 200"); time.sleep(1)
        log = sh(f"logcat -d --pid={pid()}"); stuck = max([int(x) for x in re.findall(r"Skipped (\d+) frames", log)] or [0]); lines = len(re.findall(r"LimeLog|moonlight-common", log)); anr = sh(f"logcat -d | grep -c 'ANR i[n] {PKG}'").strip()
        c = cpu(10); shot(f"logs-end-{i}"); r.append(dict(stream=up, longest_stall_s=round(stuck / 60, 1), not_responding=anr, log_lines=lines, cpu=c)); sh("input keyevent 4")
    check("stress.logs_during_stream", all(x["stream"] and x["not_responding"] == "0" and x["longest_stall_s"] < 3 for x in r), "no stall over 3 s, never reported as not responding", r); crash_check("stress.logs")


def logs_keyboard():
    """Compose looks for something to select row by row when a key moves the focus out of a list, so a long log list can block the app for many seconds."""
    end_stream(); up = launch(window="windowed"); start(); time.sleep(3); b = find("^Logs$")[-1].c; sh(f"input tap {b[0]} {b[1]}"); n = 0; t = time.time()
    while n < 1000 and time.time() - t < 120: time.sleep(3); n = max([int(x) for x in re.findall(r"Logs \((\d+)\)", " ".join(texts(None)))] or [0])
    r = []
    for key in ("61", "61", "61", "61", "20", "93", "20", "21", "22", "19", "92", "61", "61", "61"):  # Tab, Down, PageDown, Left, Right, Up, PageUp
        clear_logs(); t = time.time(); sh(f"input keyevent {key}", timeout=120); time.sleep(2)
        log = sh(f"logcat -d --pid={pid()}"); r.append((key, round(time.time() - t - 2, 1), round(max([int(x) for x in re.findall(r"Skipped (\d+) frames", log)] or [0]) / 60, 1)))
    shot("logs-keyboard"); anr = sh(f"logcat -d | grep -c 'ANR i[n] {PKG}'").strip()
    check("stress.logs_keyboard", up and n >= 900 and max(max(x[1:]) for x in r) < 3, "every key answered within 3 s with a full log", f"{n} lines; (key, answer s, longest stall s): {r}; not responding: {anr}")
    clear_logs(); [sh(f"input keyevent {k}") for k in ("20", "20", "93")]; time.sleep(1); crash_check("stress.logs_keyboard"); sh("input keyevent 4")


def soak(minutes=120):
    """Relaunches after a crash or a lost stream, so one early failure does not hide the rest. Leak trend uses the longest unbroken stretch."""
    launch(window="borderless"); runs, s, ends, t = [], [], [], time.time(); m = lambda: round((time.time() - t) / 60)
    while time.time() - t < minutes * 60:
        time.sleep(80)
        if in_stream() and pid():
            try: s.append(dict(pss(), cpu=cpu(10), min=m(), watchdog=sh("logcat -d -s com.limelight.LimeLog").count("Decoder watchdog")))
            except Exception as e: print("sample", e)
        if not in_stream() or find("Connection (Terminated|Error)"):
            c = crashes(); ends.append((m(), "crash" if "FATAL" in c else "stream ended", (re.findall(r"Exception: .*", c) or texts(None)[-4:])[:1])); shot(f"soak-end-{len(ends)}"); runs.append(s); s = []; end_stream(); time.sleep(11); clear_logs(); launch(window="borderless")
    runs.append(s); shot("soak-end"); check("soak.unbroken", not ends, f"one stream for {minutes} min", f"{len(ends)} interruptions (minute, kind, detail): {ends[:40]}"); best = max(runs, key=len); print("RUNS", [len(r) for r in runs])
    if len(best) > 5: slope("soak.leak", best, ("pss_mb", "threads", "fds", "cpu"), dict(pss_mb=40, threads=5, fds=20, cpu=25))


def run(*fns):
    install(); setup_paired()
    for f in fns: case(f); end_stream()

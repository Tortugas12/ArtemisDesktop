"""Documented behaviours (README and docs/) that no other suite covers."""
from suites.common import *


def freeform(w, h):
    t = re.search(r"\bt(\d+)\b", sh("dumpsys activity activities | grep -m1 'com.limelight.Game'")); sh(f"am task resize {t and t.group(1)} 60 60 {60+w} {60+h}")


def mode(): r = last_launch(); return r and r.get("mode")


def main():
    install(); setup_paired()

    def separate_windows():
        start(); time.sleep(2); launch(window="windowed"); o = sh("dumpsys activity activities | grep -E 'Task\\{|Hist'"); shot("claim-two-windows"); ts = {l for l in re.findall(r"Task\{\w+ #(\d+)[^\n]*(?:limelight|artemis)", o)}
        check("claim.separate_window", len(ts) >= 2 or ("DesktopMainActivity" in o and "com.limelight.Game" in o), "library and stream in separate tasks", o[:700])
    case(separate_windows)

    def profile_switch():
        end_stream(); set_prefs(fullscreenScalingStrategy="VIBEPOLLO_NATIVE_DPI", windowedScalingStrategy="INTEGER_SCALING", windowedIntegerScale=2); launch(window="borderless"); full = mode(); kb = Keyboard(); A.do("clearlog"); t = time.time(); kb.short("F"); time.sleep(5); wait_stream(25); win = mode(); shot("claim-profile")
        W, H = image().size; check("claim.fs_native", full and full.startswith(f"{W}x"), f"1:1 = {W} wide", full); check("claim.windowed_2x_profile", bool(win) and win != full, "reconnects at the windowed 2x size", win)
        n = len(A.reqs("launch", "resume")); time.sleep(6); check("claim.no_reconnect_loop", len(A.reqs("launch", "resume")) == n <= 2, "one or two reconnects, then stable", f"{n}->{len(A.reqs('launch','resume'))}")
        A.do("clearlog"); freeform(1000, 700); time.sleep(6); wait_stream(20); m = mode(); shot("claim-stepdown"); check("claim.stepdown_1x", bool(m) and 900 <= int(m.split("x")[0]) <= 1000, "2x steps down to 1x (~1000x700)", m); n = len(A.reqs("launch", "resume")); check("claim.stepdown_no_loop", n <= 2, "no resize loop", n)
        A.do("clearlog"); kb.short("M"); time.sleep(5); wait_stream(20); shot("claim-gaming"); rec("claim.gaming_1to1", "INFO", "Gaming Mode uses the full preset", mode()); kb.close()
    case(profile_switch)

    def reconnect_time():
        end_stream(); set_prefs(windowedScalingStrategy="VIBEPOLLO_NATIVE_DPI"); launch(window="windowed"); v = []
        for i in range(6):
            A.do("clearlog"); t = time.time(); freeform(1200 if i % 2 else 900, 760)
            while time.time() - t < 8 and not last_launch(): time.sleep(0.05)
            r = time.time() - t; ok = wait_stream(20); ok or [shot(f"claim-resize-novideo-{i}-{j}") or time.sleep(1) for j in range(4)]; v.append((round(r, 2), round(time.time() - t, 2) if ok else None))
        rec("claim.reconnect_1s", "INFO", "measured on the emulator; the docs no longer promise a time", f"(request, video) seconds: {v}")
    case(reconnect_time)

    def close_and_resume():
        end_stream(); set_prefs(windowMode="WINDOWED"); launch(window="windowed"); kb = Keyboard(); kb.short("Q"); time.sleep(3); start(); t = time.time(); b = wait("^Running$|Running", 20); shot("claim-running"); check("claim.running_badge", bool(b), "Running badge after disconnect", f"{time.time()-t:.1f}s {texts()[:25]}")
        click("Virtual Desktop"); time.sleep(1); A.do("clearlog"); click("^Resume"); ok = wait_stream(25); check("claim.resume", ok and bool(A.reqs("resume")), "Resume uses /resume", [r["path"] for r in A.log()][-6:]); kb.short("Q"); time.sleep(3); start(); time.sleep(3); click("Virtual Desktop"); time.sleep(1); click("Quit Active Session"); time.sleep(4); shot("claim-quit"); check("claim.quit_clears_badge", A.state()["currentgame"] == 0 and not find("^Running$"), "app closed, badge gone", texts()[:25]); kb.close()
    case(close_and_resume)

    def recapture_setting():
        for on in (True, False):
            end_stream(); set_prefs(clickToRecapturePointer=on); launch(window="borderless"); kb = Keyboard(); m = Mouse(); time.sleep(1); kb.short("Z"); time.sleep(1); m.move(5, 5); m.btn(); time.sleep(1.2); t = time.time()
            for _ in range(5): m.move(20, 0); m.delay(20)
            time.sleep(1); w = wait("Pointer Captured", 1); cap = "true" in sh("dumpsys input | grep -iE 'Pointer ?Capture.*(enable|request)'").lower(); check(f"claim.click_recapture_{on}", (rel_sum(t, 0) > 0) == on, f"recapture={on}", (cap, bool(w), rel_sum(t, 0))); kb.close(); m.close()
    case(recapture_setting)

    def island_never_hovers():
        end_stream(); set_prefs(clickToRecapturePointer=True); launch(window="borderless"); m = Mouse(); time.sleep(1)
        for _ in range(60): m.move(3, -40); m.delay(8)
        time.sleep(2); shot("claim-top-edge"); check("claim.no_hover_island", not find("^Disconnect$"), "island stays hidden", texts()[:6]); m.close()
    case(island_never_hovers)

    def metered():
        """Bitrate the host is asked for, on the same network marked unmetered and metered."""
        out = {}
        for m in ("false", "true", "false", "true"):
            sh(f"cmd netpolicy set metered-network AndroidWifi {m}"); time.sleep(2); end_stream(); n = len(open(f"{OUT}/sunshine.log", errors="replace").read()); launch(window="borderless", t=30)
            b = [int(x) for x in re.findall(r"Streaming bitrate is (\d+)", open(f"{OUT}/sunshine.log", errors="replace").read()[n:]) if x != "1000000"]; out.setdefault(m, []).append(b[-1] if b else None)
        sh("cmd netpolicy set metered-network AndroidWifi undefined"); a, b = out["false"][-1], out["true"][-1]
        check("claim.metered_keeps_bitrate", bool(a and b) and b > a * 0.9, "chosen bitrate used, or the cut is shown", out)
        sh("cmd netpolicy set metered-network AndroidWifi true"); end_stream(); set_prefs(reduceQualityOnMetered=True); n = len(open(f"{OUT}/sunshine.log", errors="replace").read()); launch(window="borderless", t=30); shot("claim-metered-reduced")
        r = [int(x) for x in re.findall(r"Streaming bitrate is (\d+)", open(f"{OUT}/sunshine.log", errors="replace").read()[n:]) if x != "1000000"]; sh("cmd netpolicy set metered-network AndroidWifi undefined"); end_stream(); set_prefs(reduceQualityOnMetered=False)
        check("claim.metered_reduced_on_request", bool(a and r) and r[-1] < a * 0.4, "about a quarter of the bitrate when the setting is on", (a, r))
    case(metered)

    def wake():
        import socket, threading
        subprocess.run('sudo sysctl -qw net.ipv4.ip_unprivileged_port_start=0', shell=True); got = []; s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); s.settimeout(12); s.bind((HOST_A, 9))
        def rx():
            try:
                while True: got.append(s.recvfrom(300)[0][:12].hex())
            except OSError: pass
        threading.Thread(target=rx, daemon=True).start()
        A.do("stop"); start(); w = wait("Wake", 40); shot("claim-wake"); click("Wake") if w else None; time.sleep(5); A.do("start"); check("claim.wake_button", bool(w), "Wake PC offered for an offline host", texts()[:20]); rec("claim.wol_packet", "INFO", "magic packet at host:9", got[:3])
    case(wake); crash_check("claims")

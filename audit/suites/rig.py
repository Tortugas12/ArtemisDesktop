"""Phase 0: proves every part of the rig before any app result is trusted."""
import time
from driver.dev import *


def main():
    print(sh("getprop ro.build.fingerprint; getprop ro.build.version.release; wm size; wm density; getprop ro.build.characteristics"))
    print(sh("pm list features | grep -E 'pc|freeform|leanback|touchscreen'"))
    print(adb("install", "-r", "-g", "../apks/release.apk", timeout=240))
    clear_logs()

    def r1_launch():
        clear(); grant(); o = start(); time.sleep(4); shot("r1-first-launch")
        check("rig.app_starts", bool(pid()), "process alive", o)
        print(texts(None)[:60])
    case(r1_launch)

    def r2_pair():
        add_host(HOST_A); time.sleep(1); shot("r2-add")
        click("^Pair Now$", 20); shot("r2-pair")
        pair_pin(A, good=False)
        w = wait("Incorrect PIN|Pairing failed", 15)
        check("rig.detects_wrong_pin", bool(w) and not A.state()["paired"], "wrong PIN refused", w)
        click("Generate New PIN"); pair_pin(A)
        w = wait("Virtual Desktop", 25); shot("r2-library")
        check("rig.pairs", bool(w) and A.state()["paired"], "paired and apps listed", texts()[:50])
    case(r2_pair)

    def r3_stream():
        t = time.time(); ok = launch(window="borderless"); shot("r3-stream")
        check("rig.stream_renders", ok, "moving video on screen", f"{time.time()-t:.1f}s top={top_activity()}")
        print([dict(p=r['path'], q=r['q']) for r in A.reqs("launch", "resume")][-2:])
        print(open(f"{OUT}/standin.log").read()[-800:])
    case(r3_stream)

    def r4_input():
        print(sh("dumpsys input | grep -A3 -i 'PointerCapture'"))
        kb = Keyboard(); t = time.time(); kb.chord("A"); time.sleep(1); k = key_events(t)
        check("rig.keyboard_reaches_host", (30, 1) in k and (30, 0) in k, "A down+up on host", k)
        m = Mouse(); time.sleep(1); t = time.time()
        for _ in range(20): m.move(10, 5); m.delay(8)
        m.btn(); time.sleep(1.5)
        ev = host_events(t)
        check("rig.mouse_reaches_host", any(e["type"] in (2, 3) for e in ev), "motion on host",
              f"n={len(ev)} relx={rel_sum(t,0)} rely={rel_sum(t,1)} btn={key_events(t)} devs={set(e['dev'] for e in ev)}")
        kb.short("X"); time.sleep(1); shot("r4-island"); print(texts(None)[:60])
        check("rig.island_opens", bool(find("Disconnect")), "Command Island visible", focus())
        kb.short("X"); g = Gamepad(); time.sleep(1); t = time.time(); g.press("A"); time.sleep(1); g.press("A"); time.sleep(1)
        check("rig.gamepad_reaches_host", any(e["code"] == 304 for e in host_events(t) if e["type"] == 1), "A button on host", host_events(t)[:6])
        g.close(); kb.short("Q"); time.sleep(3); shot("r4-after-quit")
        check("rig.quit_chord", not in_stream(), "stream closed", top_activity()); kb.close(); m.close()
    case(r4_input)

    def r5_dead_host():
        start(); A.do("stop"); time.sleep(20); shot("r5-dead"); w = find("Offline")
        check("rig.detects_dead_host", bool(w), "library shows Offline", texts()[:30]); A.do("start")
    case(r5_dead_host)

    def r6_freeform():
        print(sh("cmd activity help | grep -iE 'resize|windowing'"))
        print("windowed ok:", launch(window="windowed")); shot("r6-windowed")
        print(sh("dumpsys activity activities | grep -E 'mode=|bounds=|Task\\{' | head -20"))
    case(r6_freeform)

    def r7_links():
        """Deep links, one by one, with the app's own log lines and any toast."""
        for tag, by_name, cold in (("id_warm", 0, 0), ("name_warm", 1, 0), ("id_cold", 0, 1), ("name_cold", 1, 1), ("id_cold_again", 0, 1), ("name_cold_again", 1, 1)):
            stop(); A.do("clearlog"); A.set(currentgame=0)
            if not cold: start(); wait("Virtual Desktop", 15)
            clear_logs(); t = time.time(); ok = launch_link(by_name=bool(by_name), t=20); ui = texts(None)[-6:]
            log = [l[31:240] for l in sh("logcat -d").splitlines() if re.search(r"LimeLog|START u0|Toast|FATAL|artemis.*finish", l)]
            check(f"rig.link_{tag}", ok, "stream starts", f"{time.time()-t:.0f}s reqs={[r['path'] for r in A.log()][-8:]}"); shot(f"r7-{tag}"); print("\n".join(log[:45]), ui)
    case(r7_links)
    print("CRASHES:", crashes()[-3000:])

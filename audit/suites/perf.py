"""Release-build performance. Absolute numbers are emulator-bound; compare them with each other only."""
import statistics as st
from suites.common import *


def q(v): v = sorted(v); return dict(n=len(v), median=round(st.median(v), 1), p95=round(v[min(len(v) - 1, int(len(v) * .95))], 1), min=v[0], max=v[-1])


def pss():
    o = sh(f"dumpsys meminfo {PKG}"); g = lambda p: int((re.search(p, o) or [0, 0])[1]); p = pid()
    return dict(pss_mb=g(r"TOTAL PSS:\s+(\d+)") // 1024, java_mb=g(r"Java Heap:\s+(\d+)") // 1024, native_mb=g(r"Native Heap:\s+(\d+)") // 1024, threads=int(sh(f"ls /proc/{p}/task | wc -l") or 0), fds=int(sh(f"ls /proc/{p}/fd | wc -l") or 0), views=g(r"ViewRootImpl:\s+(\d+)"), acts=g(r"Activities:\s+(\d+)"))


def cpu(sec=10):
    p = pid(); r = lambda: sum(map(int, sh(f"cat /proc/{p}/stat").rsplit(")", 1)[1].split()[11:13])); a = r(); time.sleep(sec); return round((r() - a) / sec, 1)  # % of one core at 100 Hz


def gfx():
    o = sh(f"dumpsys gfxinfo {PKG}"); g = lambda p: (re.search(p, o) or [0, "?"])[1]
    return dict(frames=g(r"Total frames rendered: (\d+)"), janky=g(r"Janky frames: (.*)"), p50=g(r"50th percentile: (\d+)"), p95=g(r"95th percentile: (\d+)"), p99=g(r"99th percentile: (\d+)"))


def stream():
    v = []
    for _ in range(8):
        end_stream(); clear_logs(); ok = launch(window="borderless", tries=8); time.sleep(1); o = sh("logcat -d -v epoch")
        g = lambda pat: [float(m) for m in re.findall(r"^\s*(\d+\.\d+) .*" + pat, o, re.M)]; st, vid = g(r"START u0 .*limelight\.Game"), g(r"Received first video packet")
        v.append(round(vid[-1] - st[-1], 2) if ok and st and vid and vid[-1] > st[-1] else 0)
    rec("perf.launch_to_video_s", "INFO", "seconds from pressing Launch to the first video packet ; launches that ended in an error are retried and left out", dict(q([x for x in v if x] or [0]), failed=v.count(0))); time.sleep(5); base = cpu(15); m0 = pss(); kb = Keyboard(); kb.short("S"); time.sleep(2); hud = cpu(15); kb.short("S")
    rec("perf.stream_cpu", "INFO", "% of one core", dict(stream=base, with_hud=hud, **m0)); o = sh(f"dumpsys SurfaceFlinger --list | grep -i limelight"); print(o)
    sh("dumpsys SurfaceFlinger --timestats -clear -enable"); time.sleep(20); o = sh("dumpsys SurfaceFlinger --timestats -dump -maxlayers 12"); sh("dumpsys SurfaceFlinger --timestats -disable"); open(f"{OUT}/timestats.txt", "w").write(o)
    lay = [x for x in o.split("layerName = ")[1:] if "SurfaceView" in x.splitlines()[0] and "limelight.Game" in x.splitlines()[0]]; f = [(re.search(r"averageFPS = ([\d.]+)", x) or [0, "?"])[1] for x in lay]; tot = [(re.search(r"totalFrames = (\d+)", x) or [0, "?"])[1] for x in lay]
    rec("perf.stream_fps", "INFO", "60 requested; test pattern is 60", dict(fps=f, frames_in_20s=tot) if lay else "no layer stats")
    lat = []
    for i in range(25):
        t = time.time(); kb.key("A", 1); kb.key("A", 0); time.sleep(0.5); e = [x["t"] for x in host_events(t) if x["type"] == 1 and x["value"]]; lat += [round((e[0] - t) * 1000, 1)] if e else []
    rec("perf.key_to_host_ms", "INFO", "includes adb pipe", q(lat) if lat else "no events"); v = []
    kb.close(); end_stream(); set_prefs(fullscreenScalingStrategy="INTEGER_SCALING", fullscreenIntegerScale=2); launch(window="borderless", tries=8); kb = Keyboard(); time.sleep(2)
    for _ in range(8):
        A.do("clearlog"); t = time.time(); kb.short("M")
        while time.time() - t < 5 and not last_launch(): time.sleep(0.1)
        v.append(dict(reconnected=bool(last_launch()), back_s=round(time.time() - t, 2) if wait_stream(20) else None))
    rec("perf.mode_switch", "INFO", "reconnect + video", v); kb.close()


def main():
    install(); setup_paired()

    def startup():
        for kind in ("COLD", "WARM"):
            v = []
            for _ in range(12):
                if kind == "COLD": stop(); sh("echo 3 > /proc/sys/vm/drop_caches")
                else: sh("input keyevent 3"); time.sleep(1)
                m = re.search(r"TotalTime: (\d+)", start()); v.append(int(m[1]) if m else 0); time.sleep(1.5)
            rec(f"perf.start_{kind.lower()}", "INFO", "ms", q(v))
    case(startup)

    def idle():
        time.sleep(5); sh(f"dumpsys gfxinfo {PKG} reset"); c = cpu(20); g = gfx(); check("perf.idle_library_quiet", c < 5, "<5% of a core while idle", f"cpu={c}% {g} {pss()}")
    case(idle)

    def scroll():
        A.set(apps=[[i, f"Game {i:03d}", 0] for i in range(1, 501)]); stop(); start_lib(); time.sleep(6); W, H = image().size; print("apps visible", len(find("^Game \\d+$"))); assert find("^Game \\d+$"); lt = re.search(r"\bt(\d+)\b", top_activity()); sh(f"am task resize {lt.group(1)} 100 60 1800 980" if lt else "true"); time.sleep(2); sh(f"dumpsys gfxinfo {PKG} reset")
        for i in range(24): sh(f"input swipe {W//2} {H*3//4 if i % 8 < 6 else H//4} {W//2} {H//4 if i % 8 < 6 else H*3//4} 120")
        rec("perf.scroll_500_apps", "INFO", "frame times ms", dict(gfx(), **pss())); A.set(apps=[[1, "Virtual Desktop", 0]])
    case(scroll)

    case(stream); crash_check("perf")

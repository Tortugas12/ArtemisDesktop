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
        A.set(apps=[[i, f"Game {i:03d}", 0] for i in range(1, 501)]); stop(); start(); time.sleep(6); W, H = image().size; sh(f"dumpsys gfxinfo {PKG} reset")
        for i in range(24): sh(f"input swipe {W//2} {H*3//4 if i % 8 < 6 else H//4} {W//2} {H//4 if i % 8 < 6 else H*3//4} 120")
        rec("perf.scroll_500_apps", "INFO", "frame times ms", dict(gfx(), **pss())); A.set(apps=[[1, "Virtual Desktop", 0]])
    case(scroll)

    def stream():
        v = []
        for _ in range(10):
            end_stream(); t = time.time(); ok = launch(window="borderless"); v.append(round(time.time() - t, 2) if ok else 99); time.sleep(1)
        rec("perf.launch_to_video_s", "INFO", "seconds, includes ~1 s sampling", q(v)); time.sleep(5); base = cpu(15); m0 = pss(); kb = Keyboard(); kb.short("S"); time.sleep(2); hud = cpu(15); kb.short("S")
        rec("perf.stream_cpu", "INFO", "% of one core", dict(stream=base, with_hud=hud, **m0)); o = sh(f"dumpsys SurfaceFlinger --list | grep -i limelight"); print(o)
        lay = [l for l in o.splitlines() if "SurfaceView" in l and "BLAST" in l]; fr = []
        if lay:
            sh(f"dumpsys SurfaceFlinger --latency-clear '{lay[0].strip()}'"); time.sleep(5); x = [int(l.split()[1]) for l in sh(f"dumpsys SurfaceFlinger --latency '{lay[0].strip()}'").splitlines()[1:] if len(l.split()) == 3]; x = [i for i in x if 0 < i < 9e18]; fr = [(b - a) / 1e6 for a, b in zip(x, x[1:])]
        rec("perf.stream_frame_interval_ms", "INFO", "display interval", q([round(f, 1) for f in fr]) if fr else "layer latency unavailable")
        lat = []
        for i in range(25):
            t = time.time(); kb.key("A", 1); kb.key("A", 0); time.sleep(0.5); e = [x["t"] for x in host_events(t) if x["type"] == 1 and x["value"]]; lat += [round((e[0] - t) * 1000, 1)] if e else []
        rec("perf.key_to_host_ms", "INFO", "includes adb pipe", q(lat) if lat else "no events"); v = []
        for _ in range(8):
            A.do("clearlog"); t = time.time(); kb.short("M")
            while time.time() - t < 5 and not last_launch(): time.sleep(0.1)
            v.append(dict(reconnected=bool(last_launch()), back_s=round(time.time() - t, 2) if wait_stream(20) else None))
        rec("perf.mode_switch", "INFO", "reconnect + video", v); kb.close()
    case(stream); crash_check("perf")

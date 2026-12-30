"""Device driver for the audit: UI tree, screenshots, virtual input devices, host control, results."""
import json, os, re, subprocess, time, traceback, urllib.request
import xml.etree.ElementTree as ET

OUT = os.environ.get("OUT", "/tmp/audit-out")
PKG = os.environ.get("AUDIT_PKG", "dev.tortugas.artemis.desktop")
MAIN = "dev.tortugas.artemis.desktop.ui.DesktopMainActivity"
HOST_A, HOST_B = "192.168.77.2", "192.168.77.3"
os.makedirs(f"{OUT}/shots", exist_ok=True)


def adb(*a, timeout=60, check=False, inp=None):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout, input=inp)
    except subprocess.TimeoutExpired:
        return "<<timeout>>"
    o = r.stdout.decode("utf8", "replace")
    if check and r.returncode:
        raise RuntimeError(f"adb {a}: {o}{r.stderr.decode('utf8', 'replace')}")
    return o if o.strip() else o + r.stderr.decode("utf8", "replace")


def sh(cmd, timeout=60): return adb("shell", cmd, timeout=timeout)


class HostCtl:
    def __init__(self, name): self.n = name

    def _r(self, what, body=None):
        d = None if body is None else json.dumps(body).encode()
        return json.loads(urllib.request.urlopen(f"http://127.0.0.1:47000/{self.n}/{what}", data=d, timeout=30).read())

    def state(self): return self._r("state")
    def log(self): return self._r("log")
    def set(self, **k): return self._r("set", k)
    def do(self, what): return self._r(what, {})
    def reqs(self, *paths): return [r for r in self.log() if r["path"] in paths]


A, B = HostCtl("A"), HostCtl("B")


# ---------- results ----------
def rec(cid, status, expected="", actual="", **kw):
    r = dict(id=cid, status=status, expected=expected, actual=str(actual)[:1500], t=time.time(), **kw)
    with open(f"{OUT}/results.jsonl", "a") as f:
        f.write(json.dumps(r) + "\n")
    print(f"[{status:7}] {cid}: {r['actual'][:300]}", flush=True)
    return status == "PASS"


def check(cid, ok, expected, actual, **kw):
    return rec(cid, "PASS" if ok else "FAIL", expected, actual, **kw)


def case(fn):
    """Runs one case; a harness error is BLOCKED, never a pass or an app bug."""
    n = fn.__name__
    try:
        fn()
    except Exception as ex:
        shot(f"blocked-{n}")
        rec(n, "BLOCKED", "", f"{ex!r} {traceback.format_exc()[-700:]}")


# ---------- UI ----------
_u = None


def ui():
    global _u
    if _u is None:
        import uiautomator2 as u2
        _u = u2.connect()
        _u.settings["wait_timeout"] = 5
        _u.jsonrpc.setConfigurator({"waitForIdleTimeout": 0, "waitForSelectorTimeout": 0})
    return _u


def ui_stop():
    """UiAutomation suppresses accessibility services, so it must be off for Meta-key tests."""
    global _u
    if _u is not None:
        try:
            _u.stop_uiautomator()
        except Exception as e:
            print("ui_stop", e)
    _u = None


class Node:
    def __init__(s, e):
        s.a = e.attrib
        s.text, s.desc, s.pkg, s.cls = (s.a.get(k, "") for k in ("text", "content-desc", "package", "class"))
        s.b = tuple(map(int, re.findall(r"-?\d+", s.a.get("bounds", "[0,0][0,0]"))))

    @property
    def c(s): return (s.b[0] + s.b[2]) // 2, (s.b[1] + s.b[3]) // 2
    @property
    def size(s): return s.b[2] - s.b[0], s.b[3] - s.b[1]
    def __repr__(s): return f"<{s.text or s.desc or s.cls}@{s.b}>"


def dump(retries=3):
    for i in range(retries):
        try:
            return [Node(e) for e in ET.fromstring(ui().dump_hierarchy()).iter("node")]
        except Exception as e:
            err = e
            time.sleep(1)
            if i == 1:
                ui_stop()
    raise RuntimeError(f"dump failed: {err!r}")


def find(pat, nodes=None, exact=False):
    rx = re.compile(f"^{re.escape(pat)}$" if exact else pat)
    return [n for n in (nodes if nodes is not None else dump()) if rx.search(n.text) or rx.search(n.desc)]


def texts(pkg=PKG): return [n.text or n.desc for n in dump() if (n.text or n.desc) and (pkg is None or n.pkg == pkg)]


def wait(pat, t=15, exact=False, gone=False):
    end = time.time() + t
    while True:
        f = find(pat, exact=exact)
        if bool(f) != gone:
            return True if gone else f[0]
        if time.time() > end:
            return None
        time.sleep(0.4)


def tap(x, y=None):
    if isinstance(x, Node):
        x, y = x.c
    sh(f"input tap {x} {y}")


def click(pat, t=10, exact=False, last=False):
    if not wait(pat, t, exact):
        raise RuntimeError(f"no UI node matching {pat!r}; have {texts(None)[:50]}")
    f = find(pat, exact=exact)
    if not f:
        raise RuntimeError(f"node vanished: {pat!r}")
    n = f[-1 if last else 0]
    tap(n)
    time.sleep(0.5)
    return n


def shot(name):
    p = f"{OUT}/shots/{re.sub('[^A-Za-z0-9_.-]', '_', name)}.webp"
    try:
        raw = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout
        from io import BytesIO
        from PIL import Image
        i = raw.find(b"\x89PNG")
        Image.open(BytesIO(raw[i:])).convert("RGB").save(p, quality=80)
    except Exception as e:
        print("shot failed", name, e)
    return os.path.basename(p)


def image():
    from io import BytesIO
    from PIL import Image
    raw = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout
    return Image.open(BytesIO(raw[raw.find(b"\x89PNG"):])).convert("RGB")


# ---------- app control ----------
def pid(): return sh(f"pidof {PKG}").strip().split(" ")[0]
def stop(): sh(f"am force-stop {PKG}"); time.sleep(0.5)
def start(mode=5):
    """Library as a normal desktop window (5 = freeform). Without this, one full-screen stream leaves later launches full screen."""
    return sh(f"am start -W --windowingMode {mode} -n {PKG}/{MAIN}")
def clear(): sh(f"pm clear {PKG}"); time.sleep(0.5)
def crashes(): return sh("logcat -b crash -d")
def clear_logs():
    """Archives the device log before clearing it, so no evidence is lost."""
    with open(f"{OUT}/logcat-all.txt", "a") as f: f.write(sh("logcat -d") + "\n#### cleared\n")
    sh("logcat -b all -c")


def focus():
    m = re.findall(r"mCurrentFocus=.*", sh("dumpsys window displays | grep mCurrentFocus"))
    return m[-1] if m else ""


def top_activity():
    return sh("dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity'").strip()


PREF = f"/data/data/{PKG}/shared_prefs/artemis_desktop_prefs.xml"
LEGACY = f"/data/data/{PKG}/shared_prefs/{PKG}_preferences.xml"


def get_prefs():
    m = re.search(r'name="desktop_preferences_v1">(.*?)</string>', sh(f"cat {PREF}"), re.S)
    import html
    return json.loads(html.unescape(m.group(1))) if m else None


def get_legacy():
    d = {}
    try:
        for e in ET.fromstring(sh(f"cat {LEGACY}")):
            d[e.get("name")] = e.get("value") if e.get("value") is not None else e.text
    except ET.ParseError:
        pass
    return d


def write_app_file(path, content):
    own = sh(f"stat -c %u /data/data/{PKG}").strip()
    adb("shell", f"mkdir -p $(dirname {path}); cat > {path}", inp=content.encode())
    sh(f"chown -R {own}:{own} $(dirname {path}); chmod 771 $(dirname {path}); chmod 660 {path}; restorecon -R $(dirname {path})")


def set_prefs(**kw):
    """App must be stopped. Merges into the saved JSON exactly as the app stores it."""
    from xml.sax.saxutils import escape
    cur = get_prefs() or {}
    cur.update(kw)
    write_app_file(PREF, "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
                   f'    <string name="desktop_preferences_v1">{escape(json.dumps(cur), {chr(34): "&quot;"})}</string>\n</map>\n')


def grant(): sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")


def add_host(ip):
    n = find("^Add Host$") or find("Add Host|Add PC|Add host")
    tap(n[-1]); time.sleep(0.8)
    f = [x for x in dump() if "EditText" in x.cls]
    tap(f[-1]); time.sleep(0.4)
    sh(f"input text '{ip}'"); time.sleep(0.4)
    tap(find("^Add Host$")[-1])


def pair_pin(ctl, good=True):
    w = wait(r"^\d{4}$", 10)
    if not w:
        raise RuntimeError("no PIN shown")
    p = w.text
    for _ in range(20):
        if ctl.state().get("waiting_pin"):
            break
        time.sleep(0.5)
    ctl.set(pin=p if good else f"{(int(p)+1)%10000:04d}")
    return p


def setup_paired(apps=None, light=True, **state):
    """Fresh app state, host A added and paired. light: 60 fps / 20 Mbps, so software encoding on a CI runner keeps up."""
    A.do("reset")
    if apps or state:
        A.set(**({"apps": apps} if apps else {}), **state)
    clear(); grant(); start()
    wait("Add Host", 25)
    add_host(HOST_A)
    click("^Pair Now$", 20)
    pair_pin(A)
    if not wait("Virtual Desktop|Steam Big Picture" if not apps else re.escape(apps[0][1]), 25):
        raise RuntimeError(f"apps not listed after pairing: {texts()[:40]}")
    time.sleep(8)   # the app writes the pairing to disk only at its next poll; pair.kill_right_after covers that gap
    if light:
        stop(); set_prefs(preferredRefreshRate=60, bitrateMbps=20); start_lib(); wait(re.escape(apps[0][1]) if apps else "Virtual Desktop", 20)


def stream_mode():
    """freeform / fullscreen for the stream task, or '?'"""
    m = re.search(r"\* Task\{[^\n]*artemis\.desktop\.stream[^\n]*?mode=(\w+)", sh("dumpsys activity activities")); return m.group(1) if m else "?"


def in_stream(): return "com.limelight.Game" in top_activity()


def app_id(name): return next((a[0] for a in A.state()["apps"] if a[1] == name), 1)


def launch_link(app="Virtual Desktop", mode="desktop", window=None, extra="", t=40, by_name=False):
    """Launch through the public deep link."""
    from urllib.parse import quote
    q = f"host={HOST_A}&app={quote(app) if by_name else app_id(app)}" + (f"&mode={mode}" if mode else "") + (f"&window={window}" if window else "") + extra
    sh(f"am start -a android.intent.action.VIEW -d 'artemisdesktop://launch?{q}'")
    return wait_stream(t)


def start_lib():
    """start(), then ask for the app list by hand: after a cold start the app does not load it (library.cold_start_loads)."""
    start(); f = wait("^Refresh Apps$|^Refresh$|^Audit A$", 15); time.sleep(2.5); f = find("^Refresh Apps$") or find("^Audit A$") or find("^Refresh$")
    if f: tap(f[0]); time.sleep(2)


def pick_app(app="Virtual Desktop"):
    """Library in front, host A selected, app card selected."""
    start()
    for _ in range(3):
        if wait(f"^{re.escape(app)}$", 8): break
        h = find("^Audit A$")
        h = h or find("^Refresh Apps$")
        if h: tap(h[0]); time.sleep(1)
    click(f"^{re.escape(app)}$"); time.sleep(0.6)


def launch_once(app="Virtual Desktop", mode="desktop", window=None, t=40):
    """Launch from the library with the Launch Inspector, then wait for moving video."""
    pick_app(app); ns = dump(); right = lambda pat: sorted(find(pat, ns), key=lambda n: n.c[0])[-1:]
    if find("^New Window$", ns):
        for n in (right("^Desktop$" if mode == "desktop" else "^Gaming$") if mode else []) + (right("^New Window$" if window == "windowed" else "^Fullscreen$") if window else []): tap(n); time.sleep(0.25)
        n = find("^(Launch|Resume) " + re.escape(app)) or find("^(Launch|Resume)$")
        if n: tap(n[-1])
    else:
        x, y = find(f"^{re.escape(app)}$", ns)[-1].c; sh(f"input tap {x} {y}; input tap {x} {y}")
    return wait_stream(t)


def launch(app="Virtual Desktop", mode="desktop", window=None, t=40, tries=3):
    """launch_once, again if the app reports a connection error at start (stress.fullscreen_launch measures how often)."""
    for i in range(tries):
        if launch_once(app, mode, window, t): return True
        if t < 5 or not find("Connection Error"): return False
        print(f"LAUNCH-RETRY {i + 1}: {[x for x in texts(None) if 'error' in x.lower()][:3]}", flush=True)
        sh(f"am force-stop {PKG}"); A.set(currentgame=0); time.sleep(11)
    return False


def window_size():
    m = re.search(r"com\.limelight\.Game\S* bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", sh("am stack list"))
    return (int(m[3]) - int(m[1]), int(m[4]) - int(m[2])) if m else None


def wait_stream(t=40):
    """True once the surface shows moving video (two samples differ in the centre)."""
    end = time.time() + t
    while time.time() < end:
        if in_stream():
            a = image(); time.sleep(0.4); b = image()
            w, h = a.size
            pts = [(w*x//20, h*y//20) for x in range(6, 15) for y in range(6, 15)]
            sat = sum(max(b.getpixel(p)[:3]) - min(b.getpixel(p)[:3]) > 70 for p in pts)   # the host's colour bars, not a spinner
            if sat > len(pts) * 0.4 and sum(a.getpixel(p) != b.getpixel(p) for p in pts) > 3:
                if "ImmersiveMode" in focus():   # Android's first-time full-screen hint takes focus from the app
                    g = find("^Got it$")
                    if g: tap(g[0]); time.sleep(1)
                return True
            if sat <= len(pts) * 0.4 and time.time() - end + t > 6:
                g = find("^Got it$")
                if g: tap(g[0])
        time.sleep(0.5)
    return False


# ---------- virtual input devices ----------
KEY = dict(ESC=1, TAB=15, Q=16, W=17, E=18, R=19, D=32, F=33, S=31, A=30, Z=44, X=45, C=46, V=47, M=50, ENTER=28, LCTRL=29,
           LSHIFT=42, LALT=56, SPACE=57, LMETA=125, RMETA=126, B1=2, COMMA=51, UP=103, LEFT=105, RIGHT=106, DOWN=108)


class UInput:
    n = 10

    def __init__(s, name, cfg, absinfo=None, vid=0x18d1, pid=0x5000):
        UInput.n += 1
        s.id, s.name = UInput.n, name
        s.p = subprocess.Popen(["adb", "shell", "uinput -"], stdin=subprocess.PIPE, stdout=subprocess.DEVNULL,
                               stderr=open(f"{OUT}/uinput.log", "a"))
        d = dict(id=s.id, command="register", name=name, vid=vid, pid=pid + UInput.n, bus="usb",
                 configuration=[dict(type=t, data=v) for t, v in cfg])
        if absinfo:
            d["abs_info"] = [dict(code=c, info=dict(value=0, minimum=lo, maximum=hi, fuzz=0, flat=0, resolution=res))
                             for c, lo, hi, res in absinfo]
        s.w(d)
        time.sleep(1.5)

    def w(s, o): s.p.stdin.write((json.dumps(o) + "\n").encode()); s.p.stdin.flush()
    def ev(s, *e): s.w(dict(id=s.id, command="inject", events=list(e)))
    def delay(s, ms): s.w(dict(id=s.id, command="delay", duration=ms))

    def close(s):
        try:
            s.p.stdin.close(); s.p.wait(5)
        except Exception:
            s.p.kill()


class Keyboard(UInput):
    def __init__(s): super().__init__("Audit Keyboard", [(100, [1]), (101, list(range(1, 128)))])

    def key(s, k, down): s.ev(1, KEY[k], int(down), 0, 0, 0)

    def chord(s, *ks, hold=40):
        for k in ks: s.key(k, 1); s.delay(15)
        s.delay(hold)
        for k in reversed(ks): s.key(k, 0); s.delay(15)
        time.sleep(0.4)

    def short(s, letter): s.chord("LCTRL", "LALT", "LSHIFT", letter)


class Mouse(UInput):
    def __init__(s): super().__init__("Audit Mouse", [(100, [1, 2]), (101, [272, 273, 274, 275, 276]), (102, [0, 1, 6, 8])])

    def move(s, dx, dy): s.ev(2, 0, dx, 2, 1, dy, 0, 0, 0)

    def btn(s, code=272, hold=40): s.ev(1, code, 1, 0, 0, 0); s.delay(hold); s.ev(1, code, 0, 0, 0, 0)

    def wheel(s, v): s.ev(2, 8, v, 0, 0, 0)


class Gamepad(UInput):
    BT = dict(A=304, B=305, X=307, Y=308, L1=310, R1=311, SELECT=314, START=315, MODE=316)

    def __init__(s, i=0):
        super().__init__(f"Audit Pad {i}", [(100, [1, 3]), (101, [304, 305, 307, 308, 310, 311, 314, 315, 316, 317, 318]),
                                            (103, [0, 1, 2, 3, 4, 5, 16, 17])],
                         [(0, -32768, 32767, 0), (1, -32768, 32767, 0), (3, -32768, 32767, 0), (4, -32768, 32767, 0),
                          (2, 0, 255, 0), (5, 0, 255, 0), (16, -1, 1, 0), (17, -1, 1, 0)], vid=0x045e, pid=0x028e - UInput.n - 1)

    def press(s, *b, hold=80):
        for x in b: s.ev(1, s.BT[x], 1, 0, 0, 0); s.delay(20)
        s.delay(hold)
        for x in b: s.ev(1, s.BT[x], 0, 0, 0, 0); s.delay(20)
        time.sleep(0.4)

    def dpad(s, dx, dy, hold=60):
        s.ev(3, 16, dx, 3, 17, dy, 0, 0, 0); s.delay(hold); s.ev(3, 16, 0, 3, 17, 0, 0, 0, 0); time.sleep(0.35)


# ---------- what the host received ----------
def host_events(since, name=None):
    out = []
    try:
        for l in open(f"{OUT}/host-input.jsonl"):
            try:
                e = json.loads(l)
            except ValueError:
                continue
            if e["t"] >= since and (name is None or re.search(name, e["dev"], re.I)):
                out.append(e)
    except FileNotFoundError:
        pass
    return out


def key_events(since): return [(e["code"], e["value"]) for e in host_events(since) if e["type"] == 1]
def rel_sum(since, code): return sum(e["value"] for e in host_events(since) if e["type"] == 2 and e["code"] == code)

from driver.dev import *


def install():
    print(adb("install", "-r", "-g", "../apks/release.apk", timeout=240)); clear_logs()


def crash_check(cid, since_label=""):
    c = crashes()
    n = c.count("FATAL EXCEPTION") + c.count("*** *** ***")
    check(cid + ".no_crash", n == 0, "no crash in log", c[:1200] if n else "clean")
    clear_logs()
    return n


def last_launch(ctl=None):
    r = (ctl or A).reqs("launch", "resume")
    return r[-1]["q"] if r else None


def end_stream():
    sh(f"am force-stop {PKG}"); A.do("clearlog"); A.set(currentgame=0); time.sleep(1)


def toast_or_text(pat, t=8):
    end = time.time() + t
    while time.time() < end:
        m = re.search(pat, sh("logcat -d -s Toast:* NotificationService:* | tail -20") + " ".join(texts(None)))
        if m: return m.group(0)
        time.sleep(0.3)
    return None

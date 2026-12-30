#!/usr/bin/env python3
"""Vibepollo/Apollo stand-in used only by the audit.

Speaks the GameStream HTTP(S) contract used by NvHTTP.java / PairingManager.java, adds the Apollo-only
extensions (OTP, clipboard, server commands, permissions, virtual display), records every request, injects
faults on demand, and relays launch/resume/cancel to a real Sunshine so the media streams are genuine.

Admin API (loopback only): GET /<host>/state, GET /<host>/log, POST /<host>/set {json}, POST /<host>/clearlog
"""
import argparse, datetime, hashlib, json, os, re, socket, ssl, sys, threading, time, urllib.request, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit, urlencode
from xml.sax.saxutils import escape
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes


def sha(b): return hashlib.sha256(b).digest()


def aes(key, data, enc):
    c = Cipher(algorithms.AES(key), modes.ECB())
    o = c.encryptor() if enc else c.decryptor()
    return o.update(data) + o.finalize()


def make_cert(directory, name):
    os.makedirs(directory, exist_ok=True)
    kp, cp = os.path.join(directory, name + ".key"), os.path.join(directory, name + ".crt")
    if not os.path.exists(cp):
        key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        n = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, "Audit Host")])
        now = datetime.datetime.now(datetime.timezone.utc)
        cert = (x509.CertificateBuilder().subject_name(n).issuer_name(n).public_key(key.public_key())
                .serial_number(x509.random_serial_number()).not_valid_before(now - datetime.timedelta(days=2))
                .not_valid_after(now + datetime.timedelta(days=3650)).sign(key, hashes.SHA256()))
        with open(kp, "wb") as f:
            f.write(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.TraditionalOpenSSL,
                                      serialization.NoEncryption()))
        with open(cp, "wb") as f:
            f.write(cert.public_bytes(serialization.Encoding.PEM))
    with open(kp, "rb") as f:
        key = serialization.load_pem_private_key(f.read(), None)
    with open(cp, "rb") as f:
        pem = f.read()
    return key, x509.load_pem_x509_certificate(pem), pem, kp, cp


def tag(xml, name):
    m = re.search(rf"<{name}>(.*?)</{name}>", xml, re.S)
    return m.group(1) if m else None


class GameStreamClient:
    """Minimal GameStream client. Pairs with Sunshine for the relay, and self-tests the stand-in."""

    def __init__(self, ip, port, certdir, name="relay"):
        self.ip, self.port, self.https = ip, port, port - 5
        self.key, self.cert, self.pem, kp, cp = make_cert(certdir, name)
        self.ctx = ssl.create_default_context()
        self.ctx.check_hostname = False
        self.ctx.verify_mode = ssl.CERT_NONE
        self.ctx.load_cert_chain(cp, kp)

    def get(self, path, q=None, tls=False, timeout=30, body=None):
        q = dict(q or {}, uniqueid="0123456789ABCDEF", uuid=uuid.uuid4().hex, devicename="audit-relay")
        url = f"{'https' if tls else 'http'}://{self.ip}:{self.https if tls else self.port}/{path}?{urlencode(q)}"
        with urllib.request.urlopen(urllib.request.Request(url, data=body), timeout=timeout,
                                    context=self.ctx if tls else None) as r:
            return r.read().decode()

    def pair(self, pin, submit_pin=None, passphrase=None):
        salt = os.urandom(16)
        k = sha(salt + pin.encode())[:16]
        q = dict(updateState=1, phrase="getservercert", salt=salt.hex().upper(), clientcert=self.pem.hex())
        if passphrase:
            q["otpauth"] = hashlib.sha256((pin + salt.hex().upper() + passphrase).encode()).hexdigest().upper()
        if submit_pin:
            threading.Timer(1.5, submit_pin).start()
        r = self.get("pair", q, timeout=60)
        if tag(r, "paired") != "1":
            return "FAILED"
        scert = x509.load_pem_x509_certificate(bytes.fromhex(tag(r, "plaincert")))
        chal = os.urandom(16)
        r = self.get("pair", dict(updateState=1, clientchallenge=aes(k, chal, True).hex()))
        d = aes(k, bytes.fromhex(tag(r, "challengeresponse")), False)
        shash, schal = d[:32], d[32:48]
        secret = os.urandom(16)
        r = self.get("pair", dict(updateState=1, serverchallengeresp=aes(
            k, sha(schal + self.cert.signature + secret), True).hex()))
        ps = bytes.fromhex(tag(r, "pairingsecret"))
        if sha(chal + scert.signature + ps[:16]) != shash:
            return "PIN_WRONG"
        sig = self.key.sign(secret, padding.PKCS1v15(), hashes.SHA256())
        r = self.get("pair", dict(updateState=1, clientpairingsecret=(secret + sig).hex()))
        if tag(r, "paired") != "1":
            return "FAILED"
        r = self.get("pair", dict(updateState=1, phrase="pairchallenge"), tls=True)
        return "PAIRED" if tag(r, "paired") == "1" else "FAILED"


DEFAULT_APPS = [(1, "Virtual Desktop", 0), (2, "Steam Big Picture", 1), (3, "Playnite", 0), (4, "Test Game", 1)]


class Host:
    def __init__(self, name, ip, certdir, upstream=None, port=47989):
        self.name, self.ip, self.port, self.certdir, self.upstream = name, ip, port, certdir, upstream
        self.uid = str(uuid.uuid5(uuid.NAMESPACE_DNS, "audit-" + name))
        self.lock, self.log, self.cert_gen = threading.RLock(), [], 0
        self.load_cert()
        self.pin_event = threading.Event()
        self.servers = []
        self.reset()

    def load_cert(self):
        self.key, self.cert, self.pem, self.kp, self.cp = make_cert(self.certdir, f"{self.name}-{self.cert_gen}")

    def reset(self):
        self.st = dict(paired=False, pin=None, otp=None, passphrase=None, apps=[list(a) for a in DEFAULT_APPS],
                       commands=["DPI 100%", "DPI 150%", "Lock PC"], permission=0x7FFFFFFF, vd=True, vd_ready=True,
                       currentgame=0, clipboard="", mac="02:00:00:aa:bb:cc", codec=None, display_name="Audit " + self.name,
                       faults={}, delay_ms=0)
        self.pair = {}

    # faults: {"applist": {"mode": "status", "code": 503}} ; mode = status|xml|drop|garbage|hang ; optional "count"
    def fault(self, path):
        with self.lock:
            f = self.st["faults"].get(path) or self.st["faults"].get("*")
            if f and "count" in f:
                if f["count"] <= 0:
                    return None
                f["count"] -= 1
            return f

    def codec_support(self):
        if self.st["codec"] is not None:
            return self.st["codec"]
        if self.upstream:
            try:
                return tag(self.upstream.get("serverinfo", timeout=5), "ServerCodecModeSupport") or 259
            except Exception:
                return 259
        return 259

    def serverinfo(self, tls):
        s = self.st
        cmds = "".join(f"<ServerCommand>{escape(c)}</ServerCommand>" for c in s["commands"])
        busy = s["currentgame"] != 0
        return (f"<hostname>{escape(s['display_name'])}</hostname><appversion>7.1.431.-1</appversion>"
                f"<GfeVersion>3.23.0.74</GfeVersion><uniqueid>{self.uid}</uniqueid><HttpsPort>{self.port-5}</HttpsPort>"
                f"<ExternalPort>{self.port}</ExternalPort><MaxLumaPixelsHEVC>1869449984</MaxLumaPixelsHEVC>"
                f"<mac>{s['mac']}</mac><LocalIP>{self.ip}</LocalIP><Permission>{s['permission']}</Permission>"
                f"<VirtualDisplayCapable>{str(s['vd']).lower()}</VirtualDisplayCapable>"
                f"<VirtualDisplayDriverReady>{str(s['vd_ready']).lower()}</VirtualDisplayDriverReady>{cmds}"
                f"<ServerCodecModeSupport>{self.codec_support()}</ServerCodecModeSupport>"
                f"<PairStatus>{1 if tls and s['paired'] else 0}</PairStatus><currentgame>{s['currentgame']}</currentgame>"
                f"<state>SUNSHINE_SERVER_{'BUSY' if busy else 'FREE'}</state>")

    def do_pair(self, q):
        g = lambda k: q.get(k, [None])[0]
        if g("phrase") == "getservercert":
            salt = bytes.fromhex(g("salt"))
            self.pair = {"client": x509.load_pem_x509_certificate(bytes.fromhex(g("clientcert")))}
            if g("otpauth"):
                want = hashlib.sha256(((self.st["otp"] or "") + g("salt") + (self.st["passphrase"] or "")).encode()).hexdigest()
                if not self.st["otp"] or want.lower() != g("otpauth").lower():
                    return "<paired>0</paired>"
                pin = self.st["otp"]
            else:
                self.pair_gen = me = getattr(self, "pair_gen", 0) + 1
                self.pin_event.set(); self.pin_event = ev = threading.Event()   # a new request replaces a waiting one
                self.st["waiting_pin"] = True
                ok = self.st["pin"] or ev.wait(120)
                if me != self.pair_gen:
                    return "<paired>0</paired>"
                self.st["waiting_pin"] = False
                pin, self.st["pin"] = self.st["pin"], None
                if not ok or not pin:
                    return "<paired>0</paired>"
            self.pair["k"] = sha(salt + pin.encode())[:16]
            return f"<paired>1</paired><plaincert>{self.pem.hex()}</plaincert>"
        if g("clientchallenge"):
            chal = aes(self.pair["k"], bytes.fromhex(g("clientchallenge")), False)
            self.pair["secret"], self.pair["schal"] = os.urandom(16), os.urandom(16)
            body = sha(chal + self.cert.signature + self.pair["secret"]) + self.pair["schal"]
            return f"<paired>1</paired><challengeresponse>{aes(self.pair['k'], body, True).hex()}</challengeresponse>"
        if g("serverchallengeresp"):
            self.pair["chash"] = aes(self.pair["k"], bytes.fromhex(g("serverchallengeresp")), False)
            sig = self.key.sign(self.pair["secret"], padding.PKCS1v15(), hashes.SHA256())
            return f"<paired>1</paired><pairingsecret>{(self.pair['secret'] + sig).hex()}</pairingsecret>"
        if g("clientpairingsecret"):
            raw = bytes.fromhex(g("clientpairingsecret"))
            ok = sha(self.pair["schal"] + self.pair["client"].signature + raw[:16]) == self.pair["chash"][:32]
            self.st["paired"] = ok
            return f"<paired>{int(ok)}</paired>"
        if g("phrase") == "pairchallenge":
            return f"<paired>{int(self.st['paired'])}</paired>"
        return "<paired>0</paired>"

    def launch(self, verb, q):
        appid = int(q.get("appid", ["0"])[0])
        game = appid or self.st["currentgame"]
        if self.upstream:
            up = {k: v[0] for k, v in q.items() if k not in ("uniqueid", "uuid", "devicename", "appuuid", "virtualDisplay", "scaleFactor")}
            running = int(tag(self.upstream.get("serverinfo", tls=True), "currentgame") or 0)
            apps = self.upstream.get("applist", tls=True)
            up["appid"] = running or tag(apps, "ID")
            r = self.upstream.get("resume" if running else "launch", up, tls=True, timeout=60)
            m = re.search(r'status_code="(\d+)"', r)
            if not m or m.group(1) != "200":
                return None, r
            url = re.sub(r"//[^:]+:", f"//{self.ip}:", tag(r, "sessionUrl0") or "")
        else:
            url = f"rtsp://{self.ip}:48010"
        self.st["currentgame"] = game
        return (f"<sessionUrl0>{url}</sessionUrl0>" +
                ("<resume>1</resume>" if verb == "resume" else "<gamesession>1</gamesession>")), None

    def cancel(self):
        if self.upstream:
            try:
                self.upstream.get("cancel", tls=True)
            except Exception as ex:
                print("upstream cancel:", ex, flush=True)
        if not self.st["faults"].get("cancel_foreign"):
            self.st["currentgame"] = 0
        return "<cancel>1</cancel>"

    def start(self):
        if self.servers:
            return
        for tls in (False, True):
            srv = ThreadingHTTPServer((self.ip, self.port - 5 if tls else self.port), self.handler(tls))
            srv.daemon_threads = True
            if tls:
                ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
                ctx.load_cert_chain(self.cp, self.kp)
                srv.socket = ctx.wrap_socket(srv.socket, server_side=True, do_handshake_on_connect=False)
            threading.Thread(target=srv.serve_forever, daemon=True).start()
            self.servers.append(srv)

    def stop(self):
        for s in self.servers:
            s.shutdown()
            s.server_close()
        self.servers = []

    def handler(host, tls):
        class H(BaseHTTPRequestHandler):
            timeout = 150

            def log_message(self, *a): pass

            def out(self, body, code=200, ctype="application/xml"):
                b = body if isinstance(body, bytes) else body.encode()
                self.send_response(code)
                self.send_header("Content-Type", ctype)
                self.send_header("Content-Length", str(len(b)))
                self.send_header("Connection", "close")
                self.end_headers()
                self.wfile.write(b)

            def xml(self, inner, code=200, msg="OK"):
                self.out(f'<?xml version="1.0" encoding="utf-8"?><root status_code="{code}" status_message="{escape(msg)}">{inner}</root>')

            def do_POST(self):
                self.body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
                self.route()

            def do_GET(self):
                self.body = None
                self.route()

            def route(self):
                u = urlsplit(self.path)
                path, q = u.path.strip("/"), parse_qs(u.query)
                rec = dict(t=time.time(), tls=tls, method=self.command, path=path, q={
                    k: v[0] for k, v in q.items() if k not in ("clientcert", "rikey", "uuid")})
                if self.body is not None:
                    rec["body_len"], rec["body"] = len(self.body), self.body[:400].decode("utf8", "replace")
                    rec["body_sha"] = hashlib.sha256(self.body).hexdigest()
                with host.lock:
                    host.log.append(rec)
                    del host.log[:-20000]
                if host.st["delay_ms"]:
                    time.sleep(host.st["delay_ms"] / 1000)
                f = host.fault(path)
                if f:
                    rec["fault"] = f["mode"]
                    if f["mode"] == "status":
                        return self.out("", f["code"])
                    if f["mode"] == "xml":
                        return self.xml("", f["code"], f.get("msg", "injected"))
                    if f["mode"] == "garbage":
                        return self.out("<root status_code=\"200\"><broken")
                    if f["mode"] == "hang":
                        time.sleep(f.get("seconds", 60))
                    self.connection.close()
                    return
                try:
                    self.serve(path, q)
                except Exception as ex:
                    rec["error"] = repr(ex)
                    print(host.name, path, repr(ex), flush=True)
                    try:
                        self.xml("", 500, repr(ex)[:80])
                    except Exception:
                        pass

            def serve(self, path, q):
                s = host.st
                if path == "serverinfo":
                    if tls and not s["paired"]:
                        return self.xml("", 401, "The client is not authorized. Certificate verification failed.")
                    return self.xml(host.serverinfo(tls))
                if path == "pair":
                    return self.xml(host.do_pair(q))
                if path == "unpair":
                    s["paired"] = False
                    return self.xml("")
                if not tls or not s["paired"]:
                    return self.xml("", 401, "Unauthorized")
                if path == "applist":
                    return self.xml("".join(
                        f"<App><IsHdrSupported>{h}</IsHdrSupported><AppTitle>{escape(n)}</AppTitle>"
                        f"<UUID>{uuid.uuid5(uuid.NAMESPACE_OID, str(i))}</UUID><IDX>{x}</IDX><ID>{i}</ID></App>"
                        for x, (i, n, h) in enumerate(s["apps"])))
                if path in ("launch", "resume"):
                    inner, err = host.launch(path, q)
                    return self.out(err) if err else self.xml(inner)
                if path == "cancel":
                    return self.xml(host.cancel())
                if path == "actions/clipboard":
                    if self.command == "POST":
                        s["clipboard"] = self.body.decode("utf8", "replace")
                        return self.out("", ctype="text/plain")
                    return self.out(s["clipboard"], ctype="text/plain; charset=utf-8")
                return self.out("", 404)
        return H


def admin(hosts, port):
    class A(BaseHTTPRequestHandler):
        def log_message(self, *a): pass

        def reply(self, obj):
            b = json.dumps(obj).encode()
            self.send_response(200)
            self.send_header("Content-Length", str(len(b)))
            self.end_headers()
            self.wfile.write(b)

        def do_GET(self):
            n, what = self.path.strip("/").split("/")
            h = hosts[n]
            self.reply(h.log if what == "log" else dict(h.st, uid=h.uid, ip=h.ip, up=bool(h.servers)))

        def do_POST(self):
            n, what = self.path.strip("/").split("/")
            h = hosts[n]
            d = json.loads(self.rfile.read(int(self.headers.get("Content-Length") or 0)) or b"{}")
            if what == "set":
                h.st.update(d)
                if d.get("pin"):
                    h.pin_event.set()
            elif what == "clearlog":
                h.log.clear()
            elif what == "reset":
                h.reset()
            elif what == "stop":
                h.stop()
            elif what == "start":
                h.start()
            elif what == "newcert":
                up = bool(h.servers)
                h.stop()
                h.cert_gen += 1
                h.load_cert()
                if up:
                    h.start()
            self.reply({"ok": True})
    s = ThreadingHTTPServer(("127.0.0.1", port), A)
    s.daemon_threads = True
    return s


def selftest():
    import tempfile
    d = tempfile.mkdtemp()
    h = Host("T", "127.0.0.1", d, port=39989)
    h.start()
    c = GameStreamClient("127.0.0.1", 39989, d, "client")

    def sub(p): return lambda: (h.st.update(pin=p), h.pin_event.set())
    assert c.pair("1234", sub("9999")) == "PIN_WRONG" and not h.st["paired"]
    assert c.pair("1234", sub("1234")) == "PAIRED" and h.st["paired"]
    assert 'status_code="200"' in c.get("applist", tls=True)
    c.get("actions/clipboard", {"type": "text"}, tls=True, body="héllo".encode())
    assert c.get("actions/clipboard", {"type": "text"}, tls=True) == "héllo"
    h.reset()
    h.st.update(otp="4321", passphrase="pp")
    assert c.pair("4321", passphrase="bad") == "FAILED"
    assert c.pair("4321", passphrase="pp") == "PAIRED"
    h.st["faults"] = {"applist": {"mode": "status", "code": 503, "count": 1}}
    try:
        c.get("applist", tls=True)
        raise SystemExit("fault not injected")
    except urllib.error.HTTPError as e:
        assert e.code == 503
    assert "Playnite" in c.get("applist", tls=True)
    print("stand-in selftest OK")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--hosts", default="A=192.168.77.2,B=192.168.77.3")
    ap.add_argument("--certs", default="/tmp/audit-certs")
    ap.add_argument("--sunshine", help="ip:port of the real Sunshine to relay to (host A only)")
    ap.add_argument("--sunshine-auth", default="audit:audit")
    ap.add_argument("--admin", type=int, default=47000)
    a = ap.parse_args()
    if a.selftest:
        sys.exit(selftest())
    up = None
    if a.sunshine:
        import base64
        ip, p = a.sunshine.split(":")
        up = GameStreamClient(ip, int(p), a.certs, "relay")

        def submit():
            req = urllib.request.Request(f"https://{ip}:{int(p)+1}/api/pin", method="POST",
                                         data=json.dumps({"pin": "4242", "name": "audit-relay"}).encode(),
                                         headers={"Content-Type": "application/json", "Authorization":
                                                  "Basic " + base64.b64encode(a.sunshine_auth.encode()).decode()})
            try:
                print("sunshine pin:", urllib.request.urlopen(req, context=up.ctx, timeout=20).read(), flush=True)
            except urllib.error.HTTPError as e:
                print("sunshine pin error:", e.code, e.read()[:300], flush=True)
        res = up.pair("4242", submit)
        print("relay pairing with Sunshine:", res, flush=True)
        if res != "PAIRED":
            sys.exit(2)
    hosts = {}
    for i, spec in enumerate(a.hosts.split(",")):
        n, ip = spec.split("=")
        hosts[n] = Host(n, ip, a.certs, up if i == 0 else None)
        hosts[n].start()
    print("stand-in ready", flush=True)
    admin(hosts, a.admin).serve_forever()

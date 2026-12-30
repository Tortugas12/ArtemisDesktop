#!/usr/bin/env python3
"""Records what the host actually received: logs events from every virtual device Sunshine creates."""
import json, os, selectors, sys, time
import evdev
out = open(sys.argv[1], "a", buffering=1)
sel, known = selectors.DefaultSelector(), {}
while True:
    for p in evdev.list_devices():
        if p not in known:
            try:
                d = evdev.InputDevice(p)
            except OSError:
                continue
            known[p] = d
            sel.register(d, selectors.EVENT_READ)
            out.write(json.dumps(dict(t=time.time(), dev=d.name, type="ADDED")) + "\n")
    for k, _ in sel.select(timeout=0.5):
        d = k.fileobj
        try:
            for e in d.read():
                if e.type != 0:
                    out.write(json.dumps(dict(t=e.timestamp(), dev=d.name, type=e.type, code=e.code, value=e.value)) + "\n")
        except OSError:
            sel.unregister(d)
            known.pop(d.path, None)
            out.write(json.dumps(dict(t=time.time(), dev=d.name, type="REMOVED")) + "\n")

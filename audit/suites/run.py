import importlib, sys
from driver import dev
name = sys.argv[1]
try:
    importlib.import_module(f"suites.{name}").main()
finally:
    import collections, json, os
    p = f"{dev.OUT}/results.jsonl"
    if os.path.exists(p):
        print("SUMMARY", name, dict(collections.Counter(json.loads(l)["status"] for l in open(p))), flush=True)

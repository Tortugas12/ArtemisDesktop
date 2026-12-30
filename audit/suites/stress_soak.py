from suites import stress as s


# On hold at the owner's request: do not add stress_soak to suite.txt until the app has been fixed.
def main(): s.run(s.soak)

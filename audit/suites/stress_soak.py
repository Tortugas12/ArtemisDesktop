from suites import stress as s


# Two hours long: run it last, once every other suite passes on the same app code.
def main(): s.run(s.soak)

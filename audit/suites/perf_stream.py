from suites.common import *
from suites.perf import stream


def main(): install(); setup_paired(); case(stream); crash_check("perf_stream")

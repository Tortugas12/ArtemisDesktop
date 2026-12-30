from suites.common import *
from suites.inputs import meta


def main(): install(); setup_paired(); case(meta); crash_check("meta")

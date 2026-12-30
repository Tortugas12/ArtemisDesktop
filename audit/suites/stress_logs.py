"""The Logs window stays usable while a stream writes to the log."""
from suites.stress import *


def main(): run(logs_keyboard, logs_during_stream)

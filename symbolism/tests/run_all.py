"""Run every check. python3 -m symbolism.tests.run_all"""

import sys

from . import (test_almanac, test_core, test_divination, test_journal,
               test_serving, test_workshop)

SUITES = [
    ("core", test_core),
    ("divination", test_divination),
    ("workshop", test_workshop),
    ("almanac", test_almanac),
    ("journal", test_journal),
    ("serving", test_serving),
]


def main():
    failed = []
    for name, module in SUITES:
        print("\n" + "=" * 60)
        print(name)
        print("=" * 60)
        if module.run() != 0:
            failed.append(name)
    print("\n" + "=" * 60)
    if failed:
        print("FAILED: %s" % ", ".join(failed))
        return 1
    print("all %d suites passed" % len(SUITES))
    return 0


if __name__ == "__main__":
    sys.exit(main())

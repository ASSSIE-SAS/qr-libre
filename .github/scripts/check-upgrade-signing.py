import re
import subprocess
import sys

tool, baseline, candidate = sys.argv[1:]


def fingerprints(apk):
    result = subprocess.run(
        [tool, "verify", "--verbose", "--print-certs", apk],
        check=True, capture_output=True, text=True,
    )
    values = re.findall(
        r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})$",
        result.stdout,
        re.MULTILINE,
    )
    if not values:
        raise SystemExit("No signing certificate found")
    return sorted(values)


if fingerprints(baseline) != fingerprints(candidate):
    raise SystemExit("Signing certificate continuity failed")
print("Signing certificate continuity passed")

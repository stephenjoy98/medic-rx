"""Checks that a google-services.json fits MedicRx, so a wrong one shows up in the build and not as a failed sign-in.

    python3 -I tools/check_firebase.py app/google-services.json

Prints only what is right or missing, never a value from the file: the build log is public.
"""
import json
import sys

PACKAGE = "io.github.stephenjoy98.medicrx"
SHA1 = "26:D9:78:36:7C:75:E9:C9:4B:F2:AA:84:60:A1:4E:C8:3C:B1:08:C0"  # app/signing/dev.keystore


def problems(text):
    try:
        config = json.loads(text)
    except ValueError:
        return ["it isn't valid JSON"]
    clients = [c for c in config.get("client", [])
               if c.get("client_info", {}).get("android_client_info", {}).get("package_name") == PACKAGE]
    if not clients:
        return [f"it has no Android app {PACKAGE}"]
    oauth = clients[0].get("oauth_client", [])
    found = []
    hashes = {o.get("android_info", {}).get("certificate_hash", "").lower() for o in oauth}
    if SHA1.replace(":", "").lower() not in hashes:
        found.append(f"the app's SHA-1 {SHA1} isn't registered (Project settings > Your apps > Add fingerprint)")
    if not any(o.get("client_type") == 3 for o in oauth):
        found.append("there's no web client: turn on Authentication > Google")
    return found


if __name__ == "__main__":
    wrong = problems(open(sys.argv[1]).read())
    for w in wrong:
        print(f"::error title=google-services.json::{w}. Then download the file again and update the secret.")
    if not wrong:
        print("google-services.json fits: package, SHA-1 and Google sign-in are there")
    sys.exit(bool(wrong))

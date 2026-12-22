import json, urllib.request
tok = open('/workspace/tomchat/.gh_token').read().strip()
def post(path):
    req = urllib.request.Request("https://api.github.com" + path, method="POST", data=b"",
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    try:
        return urllib.request.urlopen(req, timeout=30).status
    except Exception as e:
        return repr(e)[:120]
print("rerun:", post("/repos/Tomdev920/toma/actions/runs/50949889704/rerun-failed-jobs"))

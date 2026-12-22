import json, urllib.request, time, urllib.error
tok = open('/workspace/tomchat/.gh_token').read().strip()
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=40))
def dispatch(wid):
    req = urllib.request.Request("https://api.github.com/repos/Tomdev920/toma/actions/workflows/%s/dispatches" % wid,
        data=json.dumps({"ref": "main"}).encode(), method="POST",
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json",
                 "User-Agent": "curl/8.5.0", "Content-Type": "application/json"})
    try:
        return urllib.request.urlopen(req, timeout=30).status
    except urllib.error.HTTPError as e:
        return "err %s %s" % (e.code, e.read()[:120])
for attempt in range(4):
    w = api("/repos/Tomdev920/toma/actions/workflows")
    ids = {x["path"]: x["id"] for x in w["workflows"]}
    print("workflows", list(ids))
    if ".github/workflows/release.yml" in ids:
        print("dispatch:", dispatch(ids[".github/workflows/release.yml"]))
        break
    time.sleep(8)

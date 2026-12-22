import json, urllib.request, time, urllib.error
tok = open('/workspace/tomchat/.gh_token').read().strip()
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=40))
for attempt in range(5):
    w = api("/repos/Tomdev920/toma/actions/workflows")
    ids = {x["path"]: x["id"] for x in w["workflows"]}
    print(list(ids))
    if ".github/workflows/shots.yml" in ids:
        req = urllib.request.Request("https://api.github.com/repos/Tomdev920/toma/actions/workflows/%s/dispatches" % ids[".github/workflows/shots.yml"],
            data=json.dumps({"ref": "main"}).encode(), method="POST",
            headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0", "Content-Type": "application/json"})
        print("dispatch:", urllib.request.urlopen(req, timeout=30).status)
        break
    time.sleep(8)

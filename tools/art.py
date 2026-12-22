import json, sys, urllib.request, os
tok = open('/workspace/tomchat/.gh_token').read().strip()
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=60))
run_id = sys.argv[1]
run = api("/repos/Tomdev920/toma/actions/runs/%s" % run_id)
print("run", run["status"], run["conclusion"])
arts = api("/repos/Tomdev920/toma/actions/runs/%s/artifacts" % run_id)
print("artifacts", [(a["name"], a["size_in_bytes"]) for a in arts["artifacts"]])
os.makedirs("/tmp/art", exist_ok=True)
for a in arts["artifacts"]:
    req = urllib.request.Request(a["archive_download_url"], headers={"Authorization": "Bearer " + tok, "User-Agent": "curl/8.5.0"})
    data = urllib.request.urlopen(req, timeout=180).read()
    open("/tmp/art/%s.zip" % a["name"], "wb").write(data)
    print("saved", a["name"], len(data))

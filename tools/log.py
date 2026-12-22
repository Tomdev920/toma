import json, sys, urllib.request, urllib.error, zipfile, io, re
tok = open('/workspace/tomchat/.gh_token').read().strip()
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=40))
run_id = sys.argv[1]
jobs = api("/repos/Tomdev920/toma/actions/runs/%s/jobs" % run_id)
for j in jobs["jobs"]:
    print("JOB", j["id"], j["status"], j["conclusion"])
    for s in j["steps"]:
        print("   ", s["name"], s["status"], s["conclusion"])
    try:
        req = urllib.request.Request("https://api.github.com/repos/Tomdev920/toma/actions/jobs/%d/logs" % j["id"],
            headers={"Authorization": "Bearer " + tok, "User-Agent": "curl/8.5.0"})
        data = urllib.request.urlopen(req, timeout=90).read()
        z = zipfile.ZipFile(io.BytesIO(data))
        txt = "\n".join(z.read(n).decode("utf-8", "replace") for n in z.namelist())
        open("/tmp/joblog.txt", "w").write(txt)
        print("LOG bytes", len(txt))
    except urllib.error.HTTPError as e:
        print("log err", e.code)

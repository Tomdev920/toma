import json, sys, urllib.request, urllib.error, zipfile, io
tok = open('/workspace/tomchat/.gh_token').read().strip()
run_id = sys.argv[1]
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=40))
jobs = api("/repos/Tomdev920/toma/actions/runs/%s/jobs" % run_id)
for j in jobs["jobs"]:
    print("JOB", j["id"], j["status"], j["conclusion"])
    try:
        op = urllib.request.build_opener(NoRedirect)
        req = urllib.request.Request("https://api.github.com/repos/Tomdev920/toma/actions/jobs/%d/logs" % j["id"],
            headers={"Authorization": "Bearer " + tok, "User-Agent": "curl/8.5.0"})
        try:
            op.open(req, timeout=60)
        except urllib.error.HTTPError as e:
            loc = e.headers.get("Location")
        req2 = urllib.request.Request(loc, headers={"User-Agent": "curl/8.5.0"})
        data = urllib.request.urlopen(req2, timeout=120).read()
        z = zipfile.ZipFile(io.BytesIO(data))
        txt = "\n".join(z.read(n).decode("utf-8", "replace") for n in z.namelist())
        open("/tmp/joblog.txt", "w").write(txt)
        print("LOG bytes", len(txt))
    except Exception as e:
        print("log err", repr(e)[:200])

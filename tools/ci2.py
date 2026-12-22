import json, urllib.request
tok = open('/workspace/tomchat/.gh_token').read().strip()
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=40))
r = api("/repos/Tomdev920/toma/actions/runs")
for run in r["workflow_runs"][:3]:
    jobs = api("/repos/Tomdev920/toma/actions/runs/%d/jobs" % run["id"])
    st = []
    for j in jobs["jobs"]:
        for s in j["steps"]:
            if s["status"] != "pending":
                st.append("%s=%s/%s" % (s["name"][:22], s["status"], s["conclusion"]))
    print(run["id"], run["status"], run["conclusion"], run["head_sha"][:7], "|", " ; ".join(st[-3:]))

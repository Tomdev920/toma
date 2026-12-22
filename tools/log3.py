import json, sys, urllib.request, subprocess
tok = open('/workspace/tomchat/.gh_token').read().strip()
def api(path):
    req = urllib.request.Request("https://api.github.com" + path,
        headers={"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json", "User-Agent": "curl/8.5.0"})
    return json.load(urllib.request.urlopen(req, timeout=40))
run_id = sys.argv[1]
jobs = api("/repos/Tomdev920/toma/actions/runs/%s/jobs" % run_id)
for j in jobs["jobs"]:
    print("JOB", j["status"], j["conclusion"])
    for s in j["steps"]:
        if s["conclusion"] not in (None, "success"):
            print("  FAILED STEP:", s["name"], s["conclusion"])
    out = subprocess.run(["curl","-sSL","-H","Authorization: Bearer "+tok,"-H","User-Agent: curl/8.5.0",
        "https://api.github.com/repos/Tomdev920/toma/actions/jobs/%d/logs" % j["id"]], capture_output=True)
    open("/tmp/joblog3.txt","wb").write(out.stdout)
    print("log bytes", len(out.stdout))

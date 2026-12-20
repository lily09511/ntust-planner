"""各系四年的必修清單：抓同一學年上、下學期所有年級的班級課表，整理成 public/reqs.json。
用法: python3 scripts/fetch_req.py 1152
"""
import json, sys, urllib.request, time

B = "https://querycourse.ntust.edu.tw/querycourse/api/"
SEM = sys.argv[1] if len(sys.argv) > 1 else "1152"
YEAR = SEM[:3]
D = json.load(open(f"cache/data_{SEM}.json"))

def post(path, body):
    req = urllib.request.Request(B + path, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)

out = {}
for d in D["depts"]:
    if d["sys"] != "四技":
        continue
    items = {}
    for g in d["grades"]:
        for half in ("1", "2"):
            sem = YEAR + half
            key = d["edu"] + g
            if sem == SEM:
                rows = [{"CourseNo": r["no"], "CourseName": r["name"], "RequireOption": r["req"], "CreditPoint": r["cr"]} for r in D["classes"].get(key, [])]
            else:
                try:
                    rows = post("CourseSchedule", {"Semester": sem, "Language": "zh", "EduCode": key})
                except Exception as e:
                    print("fail", key, sem, e); continue
                time.sleep(0.15)
            for r in rows:
                no = r.get("CourseNo") or ""
                if r.get("RequireOption") != "R" or not no or no[:2] in ("CC", "PE", "FE"):
                    continue  # 共同必修、體育、英文另外算
                if no[:2] != d["code"]:
                    continue  # 只收本系開的必修
                name = r["CourseName"].strip()
                cr = float(r.get("CreditPoint") or 0)
                items.setdefault(name, {"name": name, "cr": int(cr) if cr == int(cr) else cr, "grade": int(g), "half": int(half)})
    out[d["code"]] = sorted(items.values(), key=lambda x: (x["grade"], x["half"], x["name"]))
    print(d["code"], len(out[d["code"]]))

json.dump({"year": YEAR, "R": out}, open("public/reqs.json", "w"), ensure_ascii=False, separators=(",", ":"))

"""抓以前學期的上課時間，給「切換學期」看以前的課表用。
以前的學期資料不會再變，所以已經抓過的就跳過。最多抓最近 10 個學期。
用法: python3 fetch_past.py 1152   （參數是目前的學期，不抓它）
輸出: public/past/<學期>.json  格式 {課號: [課名, 老師, [節次...], 教室]}
"""
import json, os, sys, time, urllib.request

B = "https://querycourse.ntust.edu.tw/querycourse/api/"
CUR = sys.argv[1] if len(sys.argv) > 1 else ""
os.makedirs("public/past", exist_ok=True)


def nodes(s):
    out = []
    for n in (s or "").split(","):
        n = n.strip()
        if n and n != "None":
            n = n[0].upper() + n[1:]
            if n not in out:
                out.append(n)
    return out


with urllib.request.urlopen(B + "semestersinfo", timeout=30) as r:
    sems = [s["Semester"] for s in json.load(r) if not s["Semester"].endswith("H")]
sems = [s for s in sems if s != CUR and s < (CUR or "9999")][:10]

for sem in sems:
    path = f"public/past/{sem}.json"
    if os.path.exists(path):
        continue
    body = {"Semester": sem, "CourseNo": "", "CourseName": "", "CourseTeacher": "", "Dimension": "",
            "CourseNotes": "", "ForeignLanguage": 0, "OnlyGeneral": 0, "OnleyNTUST": 0, "OnlyMaster": 0,
            "OnlyUnderGraduate": 0, "OnlyNode": 0, "Language": "zh"}
    try:
        req = urllib.request.Request(B + "courses", data=json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=120) as r:
            courses = json.load(r)
    except Exception as e:
        print("跳過", sem, e)
        continue
    out = {}
    for c in courses:
        no = c.get("CourseNo")
        if not no:
            continue
        if no in out:
            for n in nodes(c.get("Node")):
                if n not in out[no][2]:
                    out[no][2].append(n)
            continue
        out[no] = [(c.get("CourseName") or "").strip(), (c.get("CourseTeacher") or "").strip(),
                   nodes(c.get("Node")), c.get("ClassRoomNo") or ""]
    if not out:
        print("沒有資料", sem)
        continue
    json.dump(out, open(path, "w"), ensure_ascii=False, separators=(",", ":"))
    print(sem, len(out), "門")
    time.sleep(1)

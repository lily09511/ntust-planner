"""抓台科大課程查詢系統的資料：全校課程 + 各系各年級班級課表（四技、二技）。
用法: python3 fetch_data.py 1152
輸出: data_<學期>.json
"""
import json, sys, time, urllib.request

B = "https://querycourse.ntust.edu.tw/querycourse/api/"
SEM = sys.argv[1] if len(sys.argv) > 1 else "1152"


def get(path):
    with urllib.request.urlopen(B + path, timeout=60) as r:
        return json.load(r)


def post(path, body):
    req = urllib.request.Request(B + path, data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.load(r)


courses = post("courses", {"Semester": SEM, "CourseNo": "", "CourseName": "", "CourseTeacher": "",
                           "Dimension": "", "CourseNotes": "", "ForeignLanguage": 0, "OnlyGeneral": 0,
                           "OnleyNTUST": 0, "OnlyMaster": 0, "OnlyUnderGraduate": 0, "OnlyNode": 0,
                           "Language": "zh"})
print("courses", len(courses))

depts, classes, names = [], {}, {}
for col in get("Colleges/"):
    cn = col["CollegeNo"]
    for d in get(f"departments?collegeNo={cn}"):
        names.setdefault(d["DeptNo"], d["Department"])
        try:
            periods = get(f"Period?deptNo={d['DeptNo']}")
        except Exception:
            continue
        for p in periods:
            if p["PeriodCode"] not in ("B0", "A0"):
                continue
            edu = cn + p["PeriodCode"] + d["DeptNo"]
            grades = get(f"Grade?eduCode={edu}")
            if not grades:
                continue
            depts.append({"code": d["DeptNo"], "name": d["Department"], "college": col["CollegeName"],
                          "sys": p["Period"], "edu": edu, "grades": [g["GradeCode"] for g in grades]})
            for g in grades:
                key = edu + g["GradeCode"]
                try:
                    rows = post("CourseSchedule", {"Semester": SEM, "Language": "zh", "EduCode": key})
                except Exception as e:
                    print("fail", key, e)
                    continue
                classes[key] = [{"no": r["CourseNo"], "name": r["CourseName"], "req": r["RequireOption"],
                                 "cls": r.get("OpenClass") or "", "cr": r["CreditPoint"],
                                 "node": r.get("Node") or "", "note": r.get("Contents") or ""} for r in rows]
                time.sleep(0.15)
            print(edu, d["Department"], p["Period"], len(grades))

json.dump({"semester": SEM, "fetched": time.strftime("%Y-%m-%d %H:%M"), "courses": courses,
           "depts": depts, "classes": classes, "deptnames": names}, open(f"cache/data_{SEM}.json", "w"), ensure_ascii=False)
print("done")

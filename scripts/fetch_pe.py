"""體育必修分配：用上學期（或本學期，若為上學期）各體育班的系級名額，找出每個系級可上的體育班與時段。
下學期的體育是全學年課程，系統會沿用上學期的項目，所以用上學期 A 班的分配對應到下學期同號 B 班。
用法: python3 fetch_pe.py 1152  → 寫入 data_<學期>.json 的 "pe"
"""
import json, sys, urllib.request, time
B = "https://querycourse.ntust.edu.tw/querycourse/api/"
SEM = sys.argv[1] if len(sys.argv) > 1 else "1152"
FALL = SEM[:3] + "1"
def post(path, body):
    req = urllib.request.Request(B + path, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as r: return json.load(r)
def get(path):
    with urllib.request.urlopen(B + path, timeout=30) as r: return json.load(r)
fall = post("courses", {"Semester": FALL, "CourseNo": "PE", "CourseName": "", "CourseTeacher": "", "Dimension": "", "CourseNotes": "",
                        "ForeignLanguage": 0, "OnlyGeneral": 0, "OnleyNTUST": 0, "OnlyMaster": 0, "OnlyUnderGraduate": 0, "OnlyNode": 0, "Language": "zh"})
pe = {}
for c in fall:
    no = c["CourseNo"]
    if not no.startswith("PE") or len(no) < 6 or no[5] not in "AB": continue
    try: res = get(f"LimitOnTheNumber?semester={FALL}&courseNo={no}&mylanguage=zh").get("Result", [])
    except Exception: continue
    target = no if SEM == FALL else no[:5] + "B" + no[6:]
    for r in res:
        key = r["EducationCode"].replace("*", "")
        pe.setdefault(key, []).append(target)
    time.sleep(0.15)
D = json.load(open(f"cache/data_{SEM}.json")); D["pe"] = pe; D["pe_from"] = FALL
json.dump(D, open(f"cache/data_{SEM}.json", "w"), ensure_ascii=False)
print(len(pe), "系級", pe.get("3B0IM2"))

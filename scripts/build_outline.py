"""把 fetch_outline.py 的結果整理成網頁用的 outline.json，只留課程宗旨／目標與課程大綱。
每門課: [宗旨目標, 課程大綱, 是否用去年大綱, 去年老師, 評分, 教科書, 評分教科書是否用去年, 去年老師]
用法: python3 build_outline.py 1152
"""
import json, sys, re
SEM = sys.argv[1] if len(sys.argv) > 1 else "1152"
O = json.load(open(f"cache/outline_{SEM}.json"))

def clean(s, n):
    s = re.sub(r"\r", "", s or "").strip()
    s = re.sub(r"\n{3,}", "\n\n", s)
    return s if len(s) <= n else s[:n].rstrip() + "…"

out = {}
for no, v in O["data"].items():
    now, prev = v.get("now") or {}, v.get("prev") or {}
    src, used = now, 0
    if not (now.get("CourseObject") or now.get("CourseContent")):
        src, used = prev, 1
    obj, content = clean(src.get("CourseObject"), 900), clean(src.get("CourseContent"), 1800)
    if content and obj and (content in obj or obj in content):
        if len(content) <= len(obj): content = ""
        else: obj = ""
    g = t = ""; gu = 0
    if now.get("CourseGrading") or now.get("CourseTextbook"):
        g, t = clean(now.get("CourseGrading"), 500), clean(now.get("CourseTextbook"), 400)
    elif prev.get("CourseGrading") or prev.get("CourseTextbook"):
        g, t, gu = clean(prev.get("CourseGrading"), 500), clean(prev.get("CourseTextbook"), 400), 1
    if not (obj or content or g or t):
        continue
    out[no] = [obj, content, used, prev.get("CourseTeacher", "") if used else "", g, t, gu, prev.get("CourseTeacher", "") if gu else ""]

json.dump({"sem": SEM, "prev": O["prev"], "O": out}, open("public/outline.json", "w"), ensure_ascii=False, separators=(",", ":"))
print(len(out), "outlines")

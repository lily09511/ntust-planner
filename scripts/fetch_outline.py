"""抓每門課的課程大綱（本學期）與去年同學期大綱（參考評分、教科書）。
用法: python3 fetch_outline.py 1152   → outline_<學期>.json
"""
import json, sys, urllib.request, concurrent.futures as cf, time
B = "https://querycourse.ntust.edu.tw/querycourse/api/"
SEM = sys.argv[1] if len(sys.argv) > 1 else "1152"
PREV = str(int(SEM[:3]) - 1) + SEM[3]
F = ['CourseTeacher','CourseObject','CourseContent','CourseTextbook','CourseRefbook','CourseGrading','CourseNote','PreCourse','CourseRemark','CourseURL']
def det(sem, no):
    for i in range(3):
        try:
            with urllib.request.urlopen(f"{B}coursedetials?semester={sem}&course_no={no}&language=zh", timeout=40) as r:
                d = json.load(r)
            d = d[0] if isinstance(d, list) and d else d
            if not isinstance(d, dict) or 'CourseNo' not in d: return None
            return {k: (d.get(k) or '').strip() for k in F if (d.get(k) or '').strip() not in ('', 'None')}
        except Exception:
            time.sleep(1 + i)
    return None
nos = [r[0] for r in json.load(open('public/data.json'))['C']]
out = {}
def job(no):
    time.sleep(0.1)
    return no, det(SEM, no), det(PREV, no)
with cf.ThreadPoolExecutor(4) as ex:
    for i, (no, a, b) in enumerate(ex.map(job, nos)):
        out[no] = {'now': a, 'prev': b}
        if i % 200 == 0: print(i, flush=True)
json.dump({'sem': SEM, 'prev': PREV, 'data': out}, open(f'cache/outline_{SEM}.json', 'w'), ensure_ascii=False)
print('done', len(out))

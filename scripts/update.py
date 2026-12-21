"""每天自動更新：找出最新學期 → 抓課程與班級課表 → 體育分配 → 整理成網頁資料。
課程大綱比較花時間（約 20 分鐘），只在週日、換學期或手動要求時更新。
用法（在專案根目錄）: python scripts/update.py [--outline]
"""
import json, os, subprocess, sys, urllib.request, datetime

B = "https://querycourse.ntust.edu.tw/querycourse/api/"
os.makedirs("cache", exist_ok=True)

with urllib.request.urlopen(B + "semestersinfo", timeout=30) as r:
    sems = [s["Semester"] for s in json.load(r) if not s["Semester"].endswith("H")]
SEM = sems[0]
print("目標學期", SEM)

def run(script):
    print("==>", script, flush=True)
    subprocess.run([sys.executable, f"scripts/{script}", SEM], check=True)

old_sem = ""
try:
    old_sem = json.load(open("public/outline.json")).get("sem", "")
except Exception:
    pass

run("fetch_data.py")
run("fetch_pe.py")
run("build_data.py")
run("fetch_req.py")

try:
    run("fetch_past.py")
except Exception as e:  # 以前學期的資料抓不到不影響今天的更新
    print("以前學期的資料沒抓到：", e)

tw_now = datetime.datetime.utcnow() + datetime.timedelta(hours=8)
if "--outline" in sys.argv or tw_now.weekday() == 6 or old_sem != SEM:
    run("fetch_outline.py")
    run("build_outline.py")
else:
    print("今天不更新課程大綱")

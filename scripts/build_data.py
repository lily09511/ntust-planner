"""把 fetch_data.py 抓到的原始資料整理成網頁用的精簡 data.json。
用法: python3 build_data.py 1152
"""
import json, sys

SEM = sys.argv[1] if len(sys.argv) > 1 else "1152"
D = json.load(open(f"cache/data_{SEM}.json"))

def nodes(s):
    out = []
    for n in (s or "").split(","):
        n = n.strip()
        if n and n != "None":
            out.append(n[0].upper() + n[1:])
    return out

merged = {}
for c in D["courses"]:
    no = c["CourseNo"]
    if no in merged:
        for n in nodes(c["Node"]):
            if n not in merged[no][5]:
                merged[no][5].append(n)
        continue
    cap = c["Restrict2"]
    merged[no] = [no, c["CourseName"].strip(), (c["CourseTeacher"] or "").strip(), float(c["CreditPoint"] or 0),
                  c["RequireOption"], nodes(c["Node"]), c["ClassRoomNo"] or "",
                  int(cap) if str(cap).isdigit() and int(cap) < 9999 else 0, c["ChooseStudent"] or 0,
                  c["Dimension"] or "", c["AllYear"], (c["Contents"] or "").replace("\r", "")]
for v in merged.values():
    v[3] = int(v[3]) if v[3] == int(v[3]) else v[3]

K = {}
for key, rows in D["classes"].items():
    seen, out = set(), []
    for r in rows:
        k = (r["no"], r["name"], r["cls"])
        if k in seen:
            continue
        seen.add(k)
        cr = float(r["cr"] or 0)
        out.append([r["no"], r["name"].strip(), r["req"], r["cls"], int(cr) if cr == int(cr) else cr])
    K[key] = out

pe = {k: [n for n in v if n in merged] for k, v in D.get("pe", {}).items()}
json.dump({"sem": SEM, "pe": pe, "peFrom": D.get("pe_from", ""), "fetched": D["fetched"], "depts": D["depts"], "names": D.get("deptnames", {}), "C": list(merged.values()), "K": K},
          open("public/data.json", "w"), ensure_ascii=False, separators=(",", ":"))
print(len(merged), "courses,", len(K), "class lists")

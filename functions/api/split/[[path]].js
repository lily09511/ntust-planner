// LINE 分帳工具的後端，跟排課助手共用同一個 KV（GROUPS），鍵的開頭是 split:
// POST /api/split        {records}  建立分帳群組，回傳代碼
// GET  /api/split/<代碼>            取回所有紀錄
// PUT  /api/split/<代碼> {records}  新增或修改紀錄（刪除是把 x 設成 1）
//
// 每筆紀錄各存一個鍵，內容放在 metadata：兩個人同時記帳不會互相蓋掉，
// 而且一次 list 就能讀完整個群組。知道代碼的人就能讀寫，所以代碼要夠長、猜不到。
// 不設過期時間：紀錄若各自過期，剩下的帳會算錯。
const ABC = "abcdefghjkmnpqrstuvwxyz23456789";
const MAX_BATCH = 35;
const MAX_META = 1024; // KV metadata 上限（位元組）
const MAX_AMOUNT = 99999999;

const json = (o, s = 200) => Response.json(o, { status: s, headers: { "Cache-Control": "no-store" } });
const okCode = c => /^[a-z2-9]{12}$/.test(c);
const okId = i => typeof i === "string" && /^[a-z0-9]{6}$/.test(i);
const okAmount = (a, min = 1) => Number.isInteger(a) && a >= min && a <= MAX_AMOUNT;
const okDate = d => typeof d === "string" && /^\d{4}-\d{2}-\d{2}$/.test(d);
const text = (t, n) => typeof t === "string" ? [...t.toWellFormed().trim()].slice(0, n).join("") : "";

function newCode() {
  // 捨棄會造成偏差的值，讓每個字元機率相同
  let s = "";
  const max = 256 - 256 % ABC.length;
  while (s.length < 12) for (const x of crypto.getRandomValues(new Uint8Array(16))) if (x < max && s.length < 12) s += ABC[x % ABC.length];
  return s;
}

// 只留下認得的欄位；不合格回傳 null
function clean(r) {
  if (!r || typeof r !== "object") return null;
  const x = r.x ? { x: 1 } : {};
  if (r.k === "g") {
    const n = text(r.n, 30);
    return n ? { k: "g", id: "g", n } : null;
  }
  if (!okId(r.id)) return null;
  if (r.k === "m") {
    const n = text(r.n, 12);
    return n ? { k: "m", id: r.id, n, ...x } : null;
  }
  if (!okAmount(r.a) || !okDate(r.d)) return null;
  if (r.k === "p") return okId(r.f) && okId(r.to) && r.f !== r.to ? { k: "p", id: r.id, f: r.f, to: r.to, a: r.a, d: r.d, ...x } : null;
  if (r.k === "e") {
    const n = text(r.n, 30);
    const s = r.s && typeof r.s === "object" ? Object.entries(r.s) : [];
    if (!n || !okId(r.p) || !s.length || s.some(([i, a]) => !okId(i) || !okAmount(a, 0))) return null;
    if (s.reduce((t, [, a]) => t + a, 0) !== r.a) return null;
    return { k: "e", id: r.id, n, a: r.a, p: r.p, s: Object.fromEntries(s), m: r.m === "c" ? "c" : "e", d: r.d, ...x };
  }
  return null;
}

// metadata 經由 HTTP 標頭傳送，中文先編碼成 ASCII 才保險
const pack = (r, u) => ({ ...r, ...(r.n ? { n: encodeURIComponent(r.n) } : {}), u });
const unpack = r => r.n ? { ...r, n: decodeURIComponent(r.n) } : r;

async function save(env, code, records) {
  const u = Date.now();
  await Promise.all(records.map(r => env.GROUPS.put(`split:${code}:${r.id}`, "", { metadata: pack(r, u) })));
  return u;
}

async function loadAll(env, code) {
  const prefix = `split:${code}:`;
  const out = [];
  let cursor;
  do {
    const page = await env.GROUPS.list({ prefix, cursor });
    for (const k of page.keys) if (k.metadata) out.push(unpack(k.metadata));
    cursor = page.list_complete ? null : page.cursor;
  } while (cursor);
  return out;
}

export async function onRequest({ request, env, params }) {
  if (!env.GROUPS) return json({ error: "後端還沒設定 KV（GROUPS）" }, 500);
  const path = params.path || [];
  const method = request.method;
  if (path.length > 1) return json({ error: "找不到這個網址" }, 404);
  const code = path[0];
  if (code !== undefined && !okCode(code)) return json({ error: "分帳連結不完整，請重新複製一次" }, 400);

  let records;
  if (method === "POST" || method === "PUT") {
    let b;
    try { b = await request.json(); } catch { return json({ error: "資料格式不對" }, 400); }
    records = Array.isArray(b?.records) && b.records.length && b.records.length <= MAX_BATCH ? b.records.map(clean) : [null];
    if (records.includes(null)) return json({ error: "資料格式不對" }, 400);
    const size = r => new TextEncoder().encode(JSON.stringify(pack(r, Date.now()))).length;
    if (records.some(r => size(r) > MAX_META)) return json({ error: "這筆的內容太長，請縮短品項名稱或減少人數" }, 400);
  }

  try {
    if (!code && method === "POST") {
      if (!records.some(r => r.k === "g") || !records.some(r => r.k === "m")) return json({ error: "資料格式不對" }, 400);
      const c = newCode();
      return json({ code: c, u: await save(env, c, records) });
    }
    if (code && method === "GET") {
      const all = await loadAll(env, code);
      if (!all.length) return json({ error: "找不到這個分帳，可能連結不完整，或是剛建立還沒同步，請一分鐘後再試" }, 404);
      return json({ records: all });
    }
    if (code && method === "PUT") {
      if (await env.GROUPS.get(`split:${code}:g`) === null) return json({ error: "找不到這個分帳" }, 404);
      return json({ u: await save(env, code, records) });
    }
  } catch {
    return json({ error: "暫時存取不到資料，稍後會再試" }, 503); // 例如 KV 額度用完
  }
  return json({ error: "不支援這個操作" }, 405);
}

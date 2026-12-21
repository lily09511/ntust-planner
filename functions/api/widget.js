// 手機桌面小工具用：GET /api/widget?name=暱稱
// 只有在網站「帳號」裡打開「開放手機桌面小工具讀取」的帳號才會回傳課表（課名、教室、時段）。
const json = (o, s = 200) => Response.json(o, { status: s, headers: { "Cache-Control": "no-store" } });
const keyOf = name => "u:" + name.normalize("NFKC").trim().toLowerCase();

export async function onRequestGet({ request, env }) {
  if (!env.GROUPS) return json({ error: "後端還沒設定" }, 500);
  const name = (new URL(request.url).searchParams.get("name") || "").trim().slice(0, 20);
  if (!name) return json({ error: "請輸入暱稱" }, 400);
  const raw = await env.GROUPS.get(keyOf(name));
  const u = raw ? JSON.parse(raw) : null;
  if (!u) return json({ error: "找不到這個暱稱" }, 404);
  const d = u.data || {};
  if (!d.widget) return json({ error: "這個帳號沒有開放小工具讀取" }, 403);
  const items = (Array.isArray(d.tt) ? d.tt : []).slice(0, 60).map(x => ({
    n: String(x[0] || "").slice(0, 40), r: String(x[1] || "").slice(0, 40),
    k: (Array.isArray(x[2]) ? x[2] : []).filter(k => /^[MTWRFSU](\d{1,2}|[A-D])$/.test(k)).slice(0, 30), c: +x[3] || 0,
  }));
  return json({ name: u.name, sem: String(d.ttSem || ""), items, updated: u.updated || 0 });
}

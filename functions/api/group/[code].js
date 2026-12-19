// GET    /api/group/ABC-DEF        → 群組內所有人的課表
// PUT    /api/group/ABC-DEF        → 加入或更新自己的課表 {token, name, courses}
// DELETE /api/group/ABC-DEF?token= → 離開群組
// 只存暱稱和課表（課號、課名、時段），不存帳號或任何個資。
const TTL = 60 * 60 * 24 * 30;
const MAX_MEMBERS = 30;
const okCode = c => /^[A-Z2-9]{3}-[A-Z2-9]{3}$/.test(c);
const okToken = t => typeof t === "string" && /^[A-Za-z0-9]{16,40}$/.test(t);

async function load(env, c) {
  const raw = await env.GROUPS.get("g:" + c);
  return raw ? JSON.parse(raw) : null;
}
// 對外不回傳 token，改用 token 的前幾碼當成員編號
function view(g) {
  return {
    title: g.title,
    members: Object.entries(g.members).map(([t, m]) => ({ id: t.slice(0, 8), name: m.name, courses: m.courses, updated: m.updated }))
  };
}
function clean(courses) {
  if (!Array.isArray(courses)) return null;
  const out = [];
  for (const c of courses.slice(0, 60)) {
    if (!Array.isArray(c)) return null;
    const [id, name, slots] = c;
    if (typeof id !== "string" || !/^[A-Za-z0-9@]{1,20}$/.test(id)) return null;
    if (!Array.isArray(slots)) return null;
    out.push([id, String(name || "").slice(0, 40), slots.filter(k => typeof k === "string" && /^[MTWRFSU]\d{1,2}$/.test(k)).slice(0, 20)]);
  }
  return out;
}

export async function onRequest({ request, env, params }) {
  if (!env.GROUPS) return Response.json({ error: "後端還沒設定 KV（GROUPS）" }, { status: 500 });
  const c = String(params.code || "").toUpperCase();
  if (!okCode(c)) return Response.json({ error: "群組代碼格式不對" }, { status: 400 });
  const g = await load(env, c);
  if (!g) return Response.json({ error: "找不到這個群組，可能代碼打錯或已過期" }, { status: 404 });

  if (request.method === "GET") return Response.json(view(g));

  if (request.method === "PUT") {
    let b;
    try { b = await request.json(); } catch { return Response.json({ error: "資料格式不對" }, { status: 400 }); }
    const name = String(b.name || "").trim().slice(0, 20);
    const courses = clean(b.courses);
    if (!okToken(b.token) || !name || !courses) return Response.json({ error: "資料格式不對" }, { status: 400 });
    if (!g.members[b.token] && Object.keys(g.members).length >= MAX_MEMBERS)
      return Response.json({ error: `群組最多 ${MAX_MEMBERS} 人` }, { status: 400 });
    g.members[b.token] = { name, courses, updated: Date.now() };
    await env.GROUPS.put("g:" + c, JSON.stringify(g), { expirationTtl: TTL });
    return Response.json(view(g));
  }

  if (request.method === "DELETE") {
    const t = new URL(request.url).searchParams.get("token");
    if (!okToken(t)) return Response.json({ error: "資料格式不對" }, { status: 400 });
    delete g.members[t];
    await env.GROUPS.put("g:" + c, JSON.stringify(g), { expirationTtl: TTL });
    return Response.json(view(g));
  }
  return new Response("Method not allowed", { status: 405 });
}

// 暱稱帳號（密碼選填），用來在不同裝置同步課表。使用同一個 KV（GROUPS）。
// 沒設密碼的帳號，只要暱稱就能登入。
// POST /api/account/register {name, password, data}  註冊並上傳目前課表
// POST /api/account/login    {name, password}        登入，取回課表
// GET  /api/account/data     (Authorization: Bearer)  取回課表
// PUT  /api/account/data     {data}                   儲存課表
// POST /api/account/logout                            登出這台裝置
// 密碼只存 PBKDF2 雜湊與鹽，不存原文。
const SESSION_TTL = 60 * 60 * 24 * 180;  // 登入狀態保留 180 天
const USER_TTL = 60 * 60 * 24 * 400;     // 400 天沒用的帳號自動刪除
const ITER = 10000;

const enc = new TextEncoder();
const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, "0")).join("");
const rand = n => hex(crypto.getRandomValues(new Uint8Array(n)));
const keyOf = name => "u:" + name.normalize("NFKC").trim().toLowerCase();
const json = (o, s = 200) => Response.json(o, { status: s });

async function hash(password, salt) {
  const k = await crypto.subtle.importKey("raw", enc.encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: enc.encode(salt), iterations: ITER }, k, 256);
  return hex(bits);
}
function same(a, b) { // 固定時間比較
  if (a.length !== b.length) return false;
  let r = 0; for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}
function cleanData(d) {
  const s = JSON.stringify(d ?? {});
  return s.length <= 20000 ? JSON.parse(s) : null; // 課表資料很小，超過 20KB 視為異常
}
async function newSession(env, ukey) {
  const t = rand(24);
  await env.GROUPS.put("s:" + t, ukey, { expirationTtl: SESSION_TTL });
  return t;
}
async function auth(request, env) {
  const t = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/, "");
  if (!/^[0-9a-f]{48}$/.test(t)) return null;
  const ukey = await env.GROUPS.get("s:" + t);
  if (!ukey) return null;
  const raw = await env.GROUPS.get(ukey);
  return raw ? { t, ukey, u: JSON.parse(raw) } : null;
}

export async function onRequest({ request, env, params }) {
  if (!env.GROUPS) return json({ error: "後端還沒設定 KV（GROUPS）" }, 500);
  const path = (params.path || []).join("/");
  const m = request.method;
  let body = {};
  if (m === "POST" || m === "PUT") { try { body = await request.json(); } catch {} }

  if (path === "register" && m === "POST") {
    const name = String(body.name || "").normalize("NFKC").trim().slice(0, 20);
    const pw = String(body.password || "");
    if (!name) return json({ error: "請輸入暱稱" }, 400);
    if (pw.length > 200) return json({ error: "密碼太長了" }, 400);
    const ukey = keyOf(name);
    if (await env.GROUPS.get(ukey)) return json({ error: "這個暱稱已經有人用了，換一個試試" }, 409);
    const data = cleanData(body.data);
    if (!data) return json({ error: "資料格式不對" }, 400);
    const salt = rand(16);
    const u = { name, salt, hash: pw ? await hash(pw, salt) : "", data, updated: Date.now(), created: Date.now() };
    await env.GROUPS.put(ukey, JSON.stringify(u), { expirationTtl: USER_TTL });
    return json({ token: await newSession(env, ukey), name, data, updated: u.updated });
  }

  if (path === "login" && m === "POST") {
    const name = String(body.name || "").trim(), pw = String(body.password || "");
    if (!name) return json({ error: "請輸入暱稱" }, 400);
    const ukey = keyOf(name);
    const raw = await env.GROUPS.get(ukey);
    const u = raw ? JSON.parse(raw) : null;
    if (!u) return json({ error: "找不到這個暱稱，要先註冊" }, 404);
    if (u.hash && !same(await hash(pw, u.salt), u.hash))
      return json({ error: pw ? "密碼不對" : "這個暱稱有設密碼，請輸入密碼" }, 401);
    return json({ token: await newSession(env, ukey), name: u.name, data: u.data, updated: u.updated });
  }

  if (path === "data") {
    const a = await auth(request, env);
    if (!a) return json({ error: "登入已過期，請重新登入" }, 401);
    if (m === "GET") return json({ name: a.u.name, data: a.u.data, updated: a.u.updated });
    if (m === "PUT") {
      const data = cleanData(body.data);
      if (!data) return json({ error: "資料格式不對" }, 400);
      a.u.data = data; a.u.updated = Date.now();
      await env.GROUPS.put(a.ukey, JSON.stringify(a.u), { expirationTtl: USER_TTL });
      return json({ updated: a.u.updated });
    }
  }

  if (path === "logout" && m === "POST") {
    const t = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/, "");
    if (/^[0-9a-f]{48}$/.test(t)) await env.GROUPS.delete("s:" + t);
    return json({ ok: true });
  }

  return json({ error: "找不到這個功能" }, 404);
}

// POST /api/group → 建立新群組，回傳群組代碼
// 需要在 Cloudflare Pages 設定一個名為 GROUPS 的 KV 綁定
const TTL = 60 * 60 * 24 * 30; // 30 天沒人更新就自動刪除
const ABC = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

function code() {
  const b = crypto.getRandomValues(new Uint8Array(6));
  const s = [...b].map(x => ABC[x % ABC.length]).join("");
  return s.slice(0, 3) + "-" + s.slice(3);
}

export async function onRequestPost({ request, env }) {
  if (!env.GROUPS) return Response.json({ error: "後端還沒設定 KV（GROUPS）" }, { status: 500 });
  let body = {};
  try { body = await request.json(); } catch {}
  const title = String(body.title || "").trim().slice(0, 30);
  for (let i = 0; i < 5; i++) {
    const c = code();
    if (await env.GROUPS.get("g:" + c)) continue;
    const g = { title, created: Date.now(), members: {} };
    await env.GROUPS.put("g:" + c, JSON.stringify(g), { expirationTtl: TTL });
    return Response.json({ code: c, title });
  }
  return Response.json({ error: "建立失敗，請再試一次" }, { status: 500 });
}

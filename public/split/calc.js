// 分帳計算，金額都是整數元

// 平分；除不盡的零頭一人多一元，從哪個人開始由 seed 決定，才不會每次都同一個人多付
export function equalSplit(amount, ids, seed = "") {
  const n = ids.length, base = Math.floor(amount / n), rest = amount - base * n;
  const start = [...seed].reduce((t, c) => t + c.charCodeAt(0), 0) % n;
  return Object.fromEntries(ids.map((id, i) => [id, base + ((i - start + n) % n < rest ? 1 : 0)]));
}

// 按餐點分：items 是 [{ a: 小計, w: [誰吃的] }]，一個人就是個人餐點，多個人就平分。
// total 是實付總額；跟餐點加總的差額（服務費或折扣）按每個人的餐點金額比例分。
export function itemSplit(items, total, seed = "") {
  const sub = {};
  let sum = 0;
  for (const { a, w } of items) { sum += a; for (const id of w) sub[id] = (sub[id] || 0) + a / w.length; }
  const ids = Object.keys(sub), turn = equalSplit(1, ids, seed); // 零頭一樣大時，先給 turn 選到的人
  const list = ids.map(id => { const x = total * sub[id] / sum, low = Math.floor(x + 1e-6); return { id, low, frac: x - low }; });
  let rest = total - list.reduce((t, x) => t + x.low, 0);
  list.sort((x, y) => Math.abs(y.frac - x.frac) > 1e-6 ? y.frac - x.frac : turn[y.id] - turn[x.id]);
  return Object.fromEntries(list.map(x => [x.id, x.low + (rest-- > 0 ? 1 : 0)]));
}

// 每個人的結餘：正的是別人欠他，負的是他欠別人
export function balances(records) {
  const b = {};
  const add = (id, a) => { b[id] = (b[id] || 0) + a; };
  for (const r of records) {
    if (r.x) continue;
    if (r.k === "e") { add(r.p, r.a); for (const [id, a] of Object.entries(r.s)) add(id, -a); }
    if (r.k === "p") { add(r.f, r.a); add(r.to, -r.a); }
  }
  return b;
}

// 結清方式：每次讓欠最多的人付給該收最多的人，最多（人數 - 1）筆
export function settle(b) {
  const left = Object.entries(b).filter(([, a]) => a).map(([id, a]) => ({ id, a }));
  const out = [];
  for (;;) {
    left.sort((x, y) => x.a - y.a || (x.id < y.id ? -1 : 1));
    const from = left[0], to = left[left.length - 1];
    if (!from || from.a >= 0) return out;
    const a = Math.min(-from.a, to.a);
    out.push({ f: from.id, to: to.id, a });
    from.a += a; to.a -= a;
  }
}

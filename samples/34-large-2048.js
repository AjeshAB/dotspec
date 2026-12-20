// 2048 with arrow buttons: slide the tiles, equal tiles merge.
const N = 4;
const COLORS = ["#EEE4DA", "#EDE0C8", "#F2B179", "#F59563", "#F67C5F", "#F65E3B", "#EDCF72", "#EDCC61"];

function rand(s) { s.seed = (s.seed * 1103515245 + 12345) % 2147483648; return s.seed / 2147483648; }

function addTile(s) {
  const free = s.g.map((v, i) => (v ? -1 : i)).filter((i) => i >= 0);
  if (!free.length) return;
  s.g[free[Math.floor(rand(s) * free.length)]] = rand(s) < 0.9 ? 2 : 4;
}

function fresh(best, seed) {
  const s = { g: new Array(N * N).fill(0), score: 0, best: best || 0, seed: seed || 11 };
  addTile(s); addTile(s);
  return s;
}

function slide(line) {
  const t = line.filter(Boolean);
  let gained = 0;
  for (let i = 0; i < t.length - 1; i++) if (t[i] === t[i + 1]) { t[i] *= 2; gained += t[i]; t.splice(i + 1, 1); }
  while (t.length < N) t.push(0);
  return [t, gained];
}

function move(s, dir) {
  let moved = false;
  for (let k = 0; k < N; k++) {
    const idx = [];
    for (let j = 0; j < N; j++) {
      const a = dir === "left" || dir === "right" ? k * N + j : j * N + k;
      idx.push(a);
    }
    if (dir === "right" || dir === "down") idx.reverse();
    const [line, gained] = slide(idx.map((i) => s.g[i]));
    idx.forEach((i, j) => { if (s.g[i] !== line[j]) moved = true; s.g[i] = line[j]; });
    s.score += gained;
  }
  if (moved) addTile(s);
  s.best = Math.max(s.best, s.score);
}

widget({
  name: "2048",
  sizes: ["large"],
  theme: { bg: "#FAF8EF", fg: "#776E65", accent: "#8F7A66", muted: "#CDC1B4" },
  initialState: fresh(0, 11),
  actions: {
    left: (ctx) => move(ctx.state, "left"),
    right: (ctx) => move(ctx.state, "right"),
    up: (ctx) => move(ctx.state, "up"),
    down: (ctx) => move(ctx.state, "down"),
    reset: (ctx) => { ctx.state = fresh(ctx.state.best, ctx.state.seed); },
  },
  render(ctx) {
    const s = ctx.state;
    const tile = (v) => Box({ align: "center" },
      Modifier.size(52).background(v ? COLORS[Math.min(COLORS.length - 1, Math.log2(v) - 1)] : "muted").cornerRadius(8),
      Text(v ? String(v) : " ", { size: v >= 1024 ? 14 : v >= 128 ? 17 : 20, weight: "bold", color: v > 4 ? "#F9F6F2" : "fg", maxLines: 1 }));
    const arrow = (label, name) => Button(label, action(name), { padH: 12, style: "title" });
    return Column({ gap: 8, align: "center" }, Modifier.padding(12),
      Row({ align: "center" }, Modifier.fillMaxWidth(),
        Text("2048", { style: "headline", weight: "bold" }),
        Spacer(),
        Text("Score " + s.score + "  Best " + s.best, { style: "caption" })),
      Column({ gap: 5 }, [0, 1, 2, 3].map((r) => Row({ gap: 5 }, [0, 1, 2, 3].map((c) => tile(s.g[r * N + c]))))),
      Row({ gap: 6 }, arrow("←", "left"), arrow("↑", "up"), arrow("↓", "down"), arrow("→", "right"), arrow("↺", "reset")));
  },
});

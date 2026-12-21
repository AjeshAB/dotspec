// Snake on a dot board. On the home screen every button press is one move; in the app it runs
// on its own with tick.
const COLS = 16, ROWS = 12;
const DIRS = { up: [0, -1], down: [0, 1], left: [-1, 0], right: [1, 0] };

function rand(s) {
  s.seed = (s.seed * 1103515245 + 12345) % 2147483648;
  return s.seed / 2147483648;
}

function newGame(best, seed) {
  const s = { snake: [[6, 6], [5, 6], [4, 6]], dir: "right", food: [11, 6], score: 0, best: best || 0, over: false, seed: seed || 7 };
  return s;
}

function placeFood(s) {
  for (let i = 0; i < 200; i++) {
    const f = [Math.floor(rand(s) * COLS), Math.floor(rand(s) * ROWS)];
    if (!s.snake.some(([x, y]) => x === f[0] && y === f[1])) { s.food = f; return; }
  }
}

function step(s) {
  if (s.over) return;
  const [dx, dy] = DIRS[s.dir];
  const head = [(s.snake[0][0] + dx + COLS) % COLS, (s.snake[0][1] + dy + ROWS) % ROWS];
  if (s.snake.some(([x, y]) => x === head[0] && y === head[1])) {
    s.over = true;
    s.best = Math.max(s.best, s.score);
    return;
  }
  s.snake.unshift(head);
  if (head[0] === s.food[0] && head[1] === s.food[1]) {
    s.score++;
    placeFood(s);
  } else {
    s.snake.pop();
  }
}

function turn(ctx, dir) {
  const s = ctx.state;
  if (s.over) { ctx.state = newGame(s.best, s.seed); return; }
  const [dx, dy] = DIRS[dir];
  const [cx, cy] = DIRS[s.dir];
  if (dx !== -cx || dy !== -cy) s.dir = dir;
  // The app ticks on its own; on the home screen a press is also the move.
  if (!ctx.inApp) step(s);
}

widget({
  name: "Snake",
  description: "Eat the dots and don't bite your tail.",
  sizes: ["large"],
  tick: 260,
  params: {
    color: Param.color("#A3E635", { label: "Snake colour" }),
    food: Param.color("#F5F5F0", { label: "Food colour" }),
  },
  theme: (ctx) => ({ bg: "#0B0F0C", fg: "#F5F5F0", accent: ctx.params.color, muted: "#1D2620" }),
  initialState: newGame(0, 7),
  actions: {
    up: (ctx) => turn(ctx, "up"),
    down: (ctx) => turn(ctx, "down"),
    left: (ctx) => turn(ctx, "left"),
    right: (ctx) => turn(ctx, "right"),
    tick: (ctx) => step(ctx.state),
  },
  render(ctx) {
    const s = ctx.state;
    const cells = new Array(COLS * ROWS).fill(0);
    s.snake.forEach(([x, y], i) => { cells[y * COLS + x] = i === 0 ? 1 : 2; });
    cells[s.food[1] * COLS + s.food[0]] = 3;
    const pad = (label, name) => Button(label, action(name), { color: "muted", textColor: "fg", padH: 14, style: "title" });
    return Column({ align: "center", gap: 8 }, Modifier.padding(14),
      Row({ align: "center" }, Modifier.fillMaxWidth(),
        Text(s.over ? "Game over" : "Snake", { style: "title", weight: "bold" }),
        Spacer(),
        Text("Score " + s.score + "  Best " + Math.max(s.best, s.score), { style: "caption", color: "accent" })),
      Board({ cols: COLS, rows: ROWS, cells, colors: ["accent", ctx.params.color + "99", ctx.params.food], cell: 10, gap: 2, track: "muted" }),
      Row({ gap: 8, align: "center" }, pad("←", "left"), pad("↑", "up"), pad("↓", "down"), pad("→", "right")));
  },
});

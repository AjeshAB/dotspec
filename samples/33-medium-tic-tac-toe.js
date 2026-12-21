// Tic-tac-toe against the phone: tap a square, the phone answers.
const LINES = [[0, 1, 2], [3, 4, 5], [6, 7, 8], [0, 3, 6], [1, 4, 7], [2, 5, 8], [0, 4, 8], [2, 4, 6]];

const winner = (b) =>
  LINES.map(([a, c, d]) => (b[a] && b[a] === b[c] && b[a] === b[d] ? b[a] : null)).find(Boolean) ||
  (b.every(Boolean) ? "draw" : null);

function reply(b) {
  // Win, block, centre, corner, anything.
  for (const who of ["O", "X"]) {
    for (const [a, c, d] of LINES) {
      const line = [b[a], b[c], b[d]];
      if (line.filter((v) => v === who).length === 2 && line.includes("")) return [a, c, d][line.indexOf("")];
    }
  }
  return [4, 0, 2, 6, 8, 1, 3, 5, 7].find((i) => !b[i]);
}

widget({
  name: "Tic-tac-toe",
  sizes: ["medium", "large"],
  params: {
    you: Param.color("#38BDF8", { label: "Your colour" }),
    phone: Param.color("#F472B6", { label: "Phone's colour" }),
  },
  theme: { bg: "#0F172A", fg: "#E2E8F0", accent: "#38BDF8", muted: "#1E293B" },
  initialState: { b: ["", "", "", "", "", "", "", "", ""], wins: 0, losses: 0 },
  actions: {
    play(ctx, { i }) {
      const s = ctx.state;
      if (s.b[i] || winner(s.b)) return;
      s.b[i] = "X";
      if (!winner(s.b)) s.b[reply(s.b)] = "O";
      const w = winner(s.b);
      if (w === "X") s.wins++;
      if (w === "O") s.losses++;
    },
    reset(ctx) { ctx.state.b = ["", "", "", "", "", "", "", "", ""]; },
  },
  render(ctx) {
    const s = ctx.state, w = winner(s.b);
    const big = ctx.size === "large";
    const cell = (i) => Box({ align: "center" },
      Modifier.size(big ? 64 : 40).background("muted").cornerRadius(10).clickable(action("play", { i })),
      Text(s.b[i] || " ", { size: big ? 30 : 22, weight: "bold", color: s.b[i] === "O" ? ctx.params.phone : ctx.params.you }));
    const board = Column({ gap: 6 }, [0, 1, 2].map((r) => Row({ gap: 6 }, [0, 1, 2].map((c) => cell(r * 3 + c)))));
    const status = w ? (w === "draw" ? "A draw" : w === "X" ? "You win" : "Phone wins") : "Your move";
    return Row({ gap: 16, align: "center", arrange: "center" }, Modifier.padding(14),
      board,
      Column({ gap: 6 },
        Text(status, { style: "title", weight: "bold" }),
        Text("You " + s.wins + "  Phone " + s.losses, { style: "caption", color: "muted" }),
        Button("New game", action("reset"))));
  },
});

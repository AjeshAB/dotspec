// A tally counter you set up in the editor: what you count, the colours and the step.
widget({
  name: "Tally counter",
  sizes: ["small"],
  params: {
    title: Param.text("Glasses of water", { label: "What you count", max: 24 }),
    goal: Param.number(8, { label: "Daily goal", min: 1, max: 99 }),
    color: Param.color("#38BDF8", { label: "Colour" }),
    resetDaily: Param.toggle(true, { label: "Start again each day" }),
  },
  theme: (ctx) => ({ bg: "#0C1A24", fg: "#F0F9FF", accent: ctx.params.color, muted: "#1E3A4C" }),
  initialState: { n: 0, day: "" },
  actions: {
    add(ctx) { fresh(ctx); ctx.state.n = Math.min(999, ctx.state.n + 1); },
    undo(ctx) { fresh(ctx); ctx.state.n = Math.max(0, ctx.state.n - 1); },
  },
  render(ctx) {
    const n = ctx.params.resetDaily && ctx.state.day !== ctx.time.date ? 0 : ctx.state.n;
    const goal = ctx.params.goal;
    return Column({ gap: 6 }, Modifier.padding(14),
      Text(ctx.params.title, { style: "caption", color: "accent", maxLines: 2 }),
      Spacer(),
      Row({ align: "center", gap: 4 },
        Text(String(n), { style: "display", maxLines: 1 }),
        Text("/ " + goal, { style: "caption", color: "muted" })),
      ProgressBar(n / goal, { segments: Math.min(goal, 12), thickness: 6, track: "muted" }, Modifier.fillMaxWidth()),
      Row({ gap: 6 }, Modifier.fillMaxWidth(),
        Button("−", action("undo"), { color: "muted", textColor: "fg", style: "title" }, Modifier.weight(1)),
        Button("+", action("add"), { style: "title" }, Modifier.weight(1))));
  },
  timeline(ctx) {
    // Redraw at midnight so a daily count starts again.
    const t = ctx.time;
    return [ctx.now + ((24 * 60 - (t.hour * 60 + t.minute)) * 60 - t.second) * 1000];
  },
});

function fresh(ctx) {
  if (ctx.params.resetDaily && ctx.state.day !== ctx.time.date) ctx.state.n = 0;
  ctx.state.day = ctx.time.date;
}

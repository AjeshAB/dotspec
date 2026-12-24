// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Progress stack",
  sizes: ["large"],
  theme: { bg: "#FAFAF9", fg: "#1C1917", accent: "#E11D48", muted: "#E7E5E4", radius: 28 },
  render(ctx) {
    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));
    return Column(
      { gap: 8 },
      Modifier.padding(20),
      Text("Time left", { style: "headline", maxLines: 1 }),
      Spacer(8),
      Row(
        Text("Today", { style: "caption" }),
        Spacer(),
        Text(pct(ctx.time.dayProgress) + "%", { style: "caption", color: "accent" }),
      ),
      Progress(ctx.time.dayProgress, { kind: "bar", thickness: 10 }, Modifier.fillMaxWidth()),
      Row(
        Text(String(Names.en.month[ctx.time.month - 1]), { style: "caption" }),
        Spacer(),
        Icon("calendar", { size: 14, color: "accent" }),
      ),
      Progress(ctx.time.monthProgress, { kind: "bar", color: "#F97316", thickness: 10 }, Modifier.fillMaxWidth()),
      Row(
        Text(String(ctx.time.year), { style: "caption" }),
        Spacer(),
        Text(pct(ctx.time.yearProgress) + "%", { style: "caption", color: "accent" }),
      ),
      Progress(ctx.time.yearProgress, { kind: "bar", color: "#0EA5E9", thickness: 10 }, Modifier.fillMaxWidth()),
      Spacer(),
      Text("Make it count.", { style: "body", color: "#78716C" }),
    );
  },
});

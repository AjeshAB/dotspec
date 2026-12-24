// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Year progress",
  sizes: ["small"],
  theme: { bg: "#F4F1EA", fg: "#1C1C1C", accent: "#1C1C1C", muted: "#D6D0C4", font: "mono", radius: 20 },
  render(ctx) {
    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));
    return Column(
      { gap: 10 },
      Modifier.padding(16),
      Text(String(ctx.time.year), { style: "caption", color: "fg" }),
      Spacer(),
      Text(pct(ctx.time.yearProgress) + "%", { style: "headline", maxLines: 1 }),
      Progress(ctx.time.yearProgress, { kind: "bar", thickness: 6 }, Modifier.fillMaxWidth()),
      Text("day " + ctx.time.dayOfYear, { style: "caption", color: "fg" }),
    );
  },
});

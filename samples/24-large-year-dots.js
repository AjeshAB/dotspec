// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Year dots",
  sizes: ["large"],
  theme: { bg: "#000000", fg: "#FFFFFF", accent: "#FF2D2D", muted: "#2B2B2B", radius: 28 },
  render(ctx) {
    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));
    return Column(
      { gap: 12 },
      Modifier.padding(16),
      Row(
        { align: "end" },
        Modifier.fillMaxWidth(),
        DotMatrix(String(ctx.time.year), { dot: 4, gap: 1, color: "fg" }),
        Spacer(),
        Text(pct(ctx.time.yearProgress) + "%", { style: "title", color: "accent", maxLines: 1 }),
      ),
      Grid({ rows: 15, cols: 25, cell: 7, gap: 4, progress: ctx.time.yearProgress }),
      Spacer(),
      Row(
        { gap: 6, align: "center" },
        Dot({ size: 6, color: "accent" }),
        Text("Day " + ctx.time.dayOfYear + " of the year", { style: "caption", color: "#9A9A9A", maxLines: 1 }),
      ),
    );
  },
});

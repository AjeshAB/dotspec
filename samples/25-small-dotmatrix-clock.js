// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Dotmatrix clock",
  sizes: ["small"],
  theme: { bg: "#0A0A0A", fg: "#F2F2F2", accent: "#FF2D2D", muted: "#262626", radius: 28 },
  render(ctx) {
    return Column(
      { gap: 10, align: "center", arrange: "center" },
      Modifier.padding(12),
      DotMatrix(ctx.time.weekdayShort + " " + ctx.time.day, { dot: 2, gap: 1, color: "accent" }),
      DotMatrix(null, { format: "hm", dot: 4, gap: 1, off: "#1A1A1A" }),
      Progress(ctx.time.dayProgress, { kind: "bar", color: "fg", size: 120, thickness: 4, segments: 24 }),
    );
  },
});

// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Malayalam christmas",
  sizes: ["medium"],
  theme: { bg: "#0E0E10", fg: "#F5F5F0", accent: "#FF4D2E", muted: "#8A8A90", font: "noto_sans_malayalam", radius: 24 },
  render(ctx) {
    return Row(
      { gap: 16, align: "center" },
      Modifier.padding(16),
      Column(
        { gap: 2 },
        Text(String(ctx.time.day), { style: "display", maxLines: 1 }),
        Text(String(Names.ml.weekday[ctx.time.weekday - 1]), { style: "caption", color: "accent" }),
      ),
      Rect({ width: 1, height: 72, color: "muted" }),
      Column(
        { gap: 6 },
        Modifier.weight(1),
        Text(Names.ml.month[ctx.time.month - 1] + " " + ctx.time.year, { style: "body", maxLines: 1 }),
        Row(
          { gap: 6 },
          Dot({ size: 8, color: "accent" }),
          Text("ക്രിസ്മസ്" + ": " + Math.max(0, ctx.daysUntil("2026-12-25")) + " ദിവസം", { style: "body", maxLines: 1 }),
        ),
      ),
    );
  },
});

// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Malayalam date",
  sizes: ["small"],
  theme: { bg: "#FFF8EC", fg: "#2B1D0E", accent: "#C8551F", muted: "#9C8466", font: "noto_sans_malayalam", radius: 28 },
  render(ctx) {
    return Column(
      { align: "center", arrange: "center" },
      Modifier.padding(16),
      Text(String(Names.ml.weekday[ctx.time.weekday - 1]), { style: "title", color: "accent", align: "center" }),
      Text(String(ctx.time.day), { style: "display", align: "center", maxLines: 1 }),
      Text(Names.ml.month[ctx.time.month - 1] + " " + ctx.time.year, { style: "caption", color: "muted", align: "center" }),
    );
  },
});

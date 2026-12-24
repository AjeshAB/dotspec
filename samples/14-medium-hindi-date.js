// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Hindi date",
  sizes: ["medium"],
  theme: { bg: "#FFF1E6", fg: "#3D1F0D", accent: "#E8590C", muted: "#B08968", font: "noto_sans_devanagari", radius: 24 },
  render(ctx) {
    return Row(
      { gap: 16, align: "center" },
      Modifier.padding(18),
      Box(
        { align: "center" },
        Modifier.padding(12).background("accent").cornerRadius(20),
        Text(String(ctx.time.day), { style: "headline", color: "#FFFFFF", align: "center", maxLines: 1 }),
      ),
      Column(
        { gap: 2 },
        Modifier.weight(1),
        Text(String(Names.hi.weekday[ctx.time.weekday - 1]), { style: "title", maxLines: 1 }),
        Text(Names.hi.month[ctx.time.month - 1] + " " + ctx.time.year, { style: "body", color: "muted", maxLines: 1 }),
      ),
    );
  },
});

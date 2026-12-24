// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Tamil calendar",
  sizes: ["large"],
  theme: { bg: "#FFFBF0", fg: "#2A1A08", accent: "#B91C1C", muted: "#A16207", font: "noto_sans_tamil", radius: 28 },
  render(ctx) {
    return Column(
      { align: "center" },
      Modifier.padding(20),
      Row(
        { arrange: "center" },
        Modifier.padding(10).background("accent").cornerRadius(16).fillMaxWidth(),
        Text(Names.ta.month[ctx.time.month - 1] + " " + ctx.time.year, { style: "title", color: "#FFFFFF", align: "center", maxLines: 1 }),
      ),
      Spacer(),
      Text(String(ctx.time.day), { style: "display", align: "center", maxLines: 1 }),
      Text(String(Names.ta.weekday[ctx.time.weekday - 1]), { style: "headline", color: "accent", align: "center", maxLines: 1 }),
      Spacer(),
      Text(Names.en.weekday[ctx.time.weekday - 1] + " · " + Names.en.month[ctx.time.month - 1] + " " + ctx.time.day, { style: "caption", color: "muted", align: "center" }),
    );
  },
});

// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Glass date",
  sizes: ["medium"],
  theme: { bg: "#1E293B", fg: "#F8FAFC", accent: "#A78BFA", muted: "#94A3B8", radius: 28 },
  render(ctx) {
    return Row(
      { gap: 12, align: "center" },
      Modifier.padding(12),
      Column(
        { align: "center" },
        Modifier.padding(14).background("#FFFFFF1F").cornerRadius(22),
        Text(String(ctx.time.monthShort), { style: "label", color: "accent", align: "center" }),
        Text(String(pad2(ctx.time.day)), { style: "display", align: "center", maxLines: 1 }),
      ),
      Column(
        { gap: 4 },
        Modifier.weight(1),
        Text(String(Names.en.weekday[ctx.time.weekday - 1]), { style: "headline", maxLines: 1 }),
        Divider({ thickness: 3, color: "accent", length: 32, radius: 2, fill: false }),
        TextClock({ format: "{hm12} {ampm}", style: "body", color: "muted", maxLines: 1 }),
      ),
    );
  },
});

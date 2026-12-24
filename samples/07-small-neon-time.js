// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Neon time",
  sizes: ["small"],
  theme: { bg: "#05010D", fg: "#F0E6FF", accent: "#FF2BD6", muted: "#3A2A55", radius: 30 },
  render(ctx) {
    return Box(
      { align: "center" },
      Modifier.padding(12),
      Column(
        { gap: 2, align: "center", arrange: "center" },
        Modifier.padding(12).background("#140A26").cornerRadius(22).fillMaxSize(),
        Row(
          { gap: 4 },
          Dot({ size: 6, color: "accent" }),
          Dot({ size: 6, color: "#22D3EE" }),
          Dot({ size: 6, color: "#A3E635" }),
        ),
        TextClock({ format: "{hm12}", style: "headline", color: "accent", align: "center", maxLines: 1 }),
        TextClock({ format: "{ampm} · " + ctx.time.weekdayShort, style: "label", color: "#22D3EE", align: "center" }),
      ),
    );
  },
});

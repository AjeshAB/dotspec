// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Minimal clock",
  sizes: ["small"],
  theme: { bg: "#0E0E10", fg: "#F5F5F0", accent: "#FF4D2E", muted: "#6B6B70", radius: 24 },
  render(ctx) {
    return Column(
      { align: "start" },
      Modifier.padding(16),
      Text(ctx.time.weekdayShort + " " + ctx.time.day, { style: "caption", color: "accent" }),
      Spacer(),
      TextClock({ format: "{hm}", style: "display", maxLines: 1 }),
      Text(String(Names.en.month[ctx.time.month - 1]), { style: "caption", color: "muted" }),
    );
  },
});

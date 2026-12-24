// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Day progress",
  sizes: ["medium"],
  theme: { bg: "#18181B", fg: "#FAFAFA", accent: "#F59E0B", muted: "#3F3F46", radius: 24 },
  render(ctx) {
    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));
    return Column(
      { gap: 10 },
      Modifier.padding(16),
      Row(
        { align: "center" },
        TextClock({ format: "{hm}", style: "headline", maxLines: 1 }),
        Spacer(),
        Text(Names.en.weekday[ctx.time.weekday - 1] + ", " + ctx.time.day + " " + ctx.time.monthShort, { style: "caption", color: "accent" }),
      ),
      Spacer(),
      Progress(ctx.time.dayProgress, { kind: "bar", thickness: 10 }, Modifier.fillMaxWidth()),
      Text(pct(ctx.time.dayProgress) + "% of today is gone", { style: "caption", color: "#A1A1AA" }),
    );
  },
});

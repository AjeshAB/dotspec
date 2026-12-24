// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Retro terminal",
  sizes: ["large"],
  uses: ["battery", "weather"],
  theme: { bg: "#0A0F0A", fg: "#39FF14", accent: "#39FF14", muted: "#1E4D1A", font: "mono", radius: 12 },
  render(ctx) {
    const bat = () => ctx.system.battery || { level: "--", fraction: 0, charging: false };
    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);
    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));
    return Column(
      { gap: 6 },
      Modifier.padding(18),
      Text("> dotwidget --status", { style: "caption", color: "muted" }),
      Divider({ thickness: 1, color: "muted" }),
      TextClock({ format: "TIME    {hm}", style: "title", maxLines: 1 }),
      Text("DATE    " + ctx.time.year + "-" + pad2(ctx.time.month) + "-" + pad2(ctx.time.day), { style: "title", maxLines: 1 }),
      Text("DAY     " + Names.en.weekday[ctx.time.weekday - 1], { style: "title", maxLines: 1 }),
      Text("BATT    " + bat().level + "%", { style: "title", maxLines: 1 }),
      Text("TEMP    " + wx("temp", "--") + "C", { style: "title", maxLines: 1 }),
      Spacer(),
      Divider({ thickness: 1, color: "muted" }),
      Text("year " + pct(ctx.time.yearProgress) + "% complete_", { style: "caption" }),
    );
  },
});

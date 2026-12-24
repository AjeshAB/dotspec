// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Dashboard",
  sizes: ["large"],
  uses: ["weather", "battery"],
  theme: { bg: "#0F0F12", fg: "#F4F4F5", accent: "#22C55E", muted: "#52525B", radius: 28 },
  render(ctx) {
    const bat = () => ctx.system.battery || { level: "--", fraction: 0, charging: false };
    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);
    return Column(
      { gap: 12 },
      Modifier.padding(18),
      Text(Names.en.weekday[ctx.time.weekday - 1] + ", " + ctx.time.day + " " + Names.en.month[ctx.time.month - 1], { style: "caption", color: "accent" }),
      TextClock({ format: "{hm}", style: "display", maxLines: 1 }),
      Row(
        { gap: 10, align: "center" },
        Modifier.padding(12).background("#1C1C21").cornerRadius(18).fillMaxWidth(),
        Icon(wx("icon", "cloud"), { size: 28, color: "#FACC15" }),
        Column(
          Modifier.weight(1),
          Text(wx("temp", "--") + "° " + wx("condition", ""), { style: "body", maxLines: 1 }),
          Text(String(wx("place", "")), { style: "caption", color: "#A1A1AA", maxLines: 1 }),
        ),
      ),
      Row(
        { gap: 8, align: "center" },
        Icon("battery", { size: 16, color: "accent" }),
        Progress(bat().fraction, { kind: "bar", thickness: 8 }, Modifier.weight(1)),
        Text(bat().level + "%", { style: "caption", maxLines: 1 }),
      ),
      Spacer(),
      Row(
        { gap: 6, align: "center" },
        Dot({ size: 8, color: "accent" }),
        Text(Math.max(0, ctx.daysUntil("2027-01-01")) + " days to " + "New Year", { style: "body", maxLines: 1 }),
      ),
    );
  },
});

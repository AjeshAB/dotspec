// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "World clocks",
  sizes: ["medium"],
  theme: { bg: "#F7F7F5", fg: "#151515", accent: "#0F766E", muted: "#8D8D88", radius: 24 },
  render(ctx) {
    return Row(
      { gap: 8, align: "center" },
      Modifier.padding(16),
      Column(
        { align: "center" },
        Modifier.weight(1),
        Text("Kochi", { style: "label", color: "accent", align: "center" }),
        TextClock({ format: "{hm}", style: "headline", align: "center", maxLines: 1 }),
        Text(String(ctx.time.weekdayShort), { style: "caption", color: "muted", align: "center" }),
      ),
      Column(
        { align: "center" },
        Modifier.weight(1),
        Text("Dubai", { style: "label", color: "accent", align: "center" }),
        TextClock({ format: "{hm}", zone: "Asia/Dubai", style: "headline", align: "center", maxLines: 1 }),
        Text(String(ctx.at(ctx.now, "Asia/Dubai").weekdayShort), { style: "caption", color: "muted", align: "center" }),
      ),
      Column(
        { align: "center" },
        Modifier.weight(1),
        Text("London", { style: "label", color: "accent", align: "center" }),
        TextClock({ format: "{hm}", zone: "Europe/London", style: "headline", align: "center", maxLines: 1 }),
        Text(String(ctx.at(ctx.now, "Europe/London").weekdayShort), { style: "caption", color: "muted", align: "center" }),
      ),
    );
  },
});

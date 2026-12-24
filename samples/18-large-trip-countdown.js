// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Trip countdown",
  sizes: ["large"],
  theme: { bg: "#064E3B", fg: "#ECFDF5", accent: "#FBBF24", muted: "#0F766E", radius: 30 },
  render(ctx) {
    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));
    const span = (from, to) => { const total = ctx.daysUntil(to) - ctx.daysUntil(from); return total <= 0 ? 1 : Math.max(0, Math.min(1, -ctx.daysUntil(from) / total)); };
    return Column(
      { gap: 14, align: "center" },
      Modifier.padding(20),
      Row(
        { gap: 6, align: "center" },
        Icon("pin", { size: 18, color: "accent" }),
        Text("Munnar trip", { style: "title", maxLines: 1 }),
      ),
      Spacer(),
      Box(
        { align: "center" },
        Progress(span("2026-12-01", "2027-02-14"), { kind: "ring", size: 150, thickness: 14 }),
        Column(
          { align: "center" },
          Text(String(Math.max(0, ctx.daysUntil("2027-02-14"))), { style: "display", align: "center", maxLines: 1 }),
          Text("days left", { style: "caption", align: "center" }),
        ),
      ),
      Spacer(),
      Text("14 Feb" + " · " + pct(span("2026-12-01", "2027-02-14")) + "% of the wait done", { style: "caption", align: "center" }),
    );
  },
});

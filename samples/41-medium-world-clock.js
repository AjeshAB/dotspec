// Your time next to two places you pick in the editor. Clocks tick on their own.
function place(zone) { return zone.split("/").pop().replace(/_/g, " "); }

widget({
  name: "World clock",
  sizes: ["medium"],
  params: {
    first: Param.zone("Asia/Dubai", { label: "First place" }),
    second: Param.zone("Europe/London", { label: "Second place" }),
    twelve: Param.toggle(false, { label: "12-hour clock" }),
  },
  theme: { bg: "#F8FAFC", fg: "#0F172A", accent: "#2563EB", muted: "#64748B" },
  render(ctx) {
    const fmt = ctx.params.twelve ? "{hm12} {ampm}" : "hm";
    const clock = (label, zone) => Column({ align: "center", gap: 2 }, Modifier.weight(1),
      Text(label, { style: "label", color: "accent", align: "center", maxLines: 1 }),
      TextClock({ format: fmt, zone: zone, style: "headline", align: "center" }),
      Text(zone ? ctx.at(ctx.now, zone).weekdayShort : ctx.time.weekdayShort, { style: "caption", color: "muted", align: "center" }));
    return Row({ align: "center" }, Modifier.padding(16),
      clock("Here", undefined), clock(place(ctx.params.first), ctx.params.first), clock(place(ctx.params.second), ctx.params.second));
  },
  timeline(ctx) {
    // Weekdays in other zones change at their midnight; check again every hour.
    return [ctx.now + 3600000];
  },
});

// A countdown you set up without code: the event, its date, an icon and the colours.
widget({
  name: "Countdown",
  sizes: ["small", "medium"],
  params: {
    title: Param.text("Onam", { label: "Event", max: 24 }),
    date: Param.date("2027-08-26", { label: "Date" }),
    icon: Param.icon("sparkle", { label: "Icon" }),
    accent: Param.color("#FBBF24", { label: "Accent" }),
    bg: Param.color("#1C1917", { label: "Background" }),
    unit: Param.choice("days", [{ value: "days", label: "Days" }, { value: "weeks", label: "Weeks" }], { label: "Count in" }),
  },
  theme: (ctx) => ({ bg: ctx.params.bg, fg: "#FAFAF9", accent: ctx.params.accent, muted: "#A8A29E" }),
  render(ctx) {
    const p = ctx.params;
    const days = Math.max(0, ctx.daysUntil(p.date));
    const value = p.unit === "weeks" ? Math.floor(days / 7) : days;
    const unit = p.unit === "weeks" ? (value === 1 ? "week" : "weeks") : (value === 1 ? "day" : "days");
    const big = Text(days === 0 ? "Today" : String(value), { style: "display", maxLines: 1 });
    const label = Text(days === 0 ? p.title : unit + " to " + p.title, { style: "caption", color: "muted", maxLines: 2 });
    if (ctx.size === "small") {
      return Column(Modifier.padding(16), Icon(p.icon, { size: 22, color: "accent" }), Spacer(), big, label);
    }
    return Row({ gap: 16, align: "center" }, Modifier.padding(18),
      Box({ align: "center" }, Modifier.size(72).background(p.accent + "33").pill(), Icon(p.icon, { size: 36, color: "accent" })),
      Column(Modifier.weight(1), big, label));
  },
});

// The next alarm on this phone and whether Do Not Disturb is on. Android only: iPhones don't
// share alarms with widgets.
widget({
  name: "Next alarm",
  sizes: ["small"],
  uses: ["alarm", "dnd", "audio"],
  theme: { bg: "#1E1B4B", fg: "#EEF2FF", accent: "#A5B4FC", muted: "#6366F1" },
  render(ctx) {
    const next = ctx.system.alarm && ctx.system.alarm.next;
    const t = next ? ctx.at(next) : null;
    const dnd = ctx.system.dnd && ctx.system.dnd.on;
    const ringer = ctx.system.audio && ctx.system.audio.ringer;
    return Column({ gap: 4 }, Modifier.padding(16),
      Row({ gap: 6, align: "center" }, Icon("bell", { size: 16, color: "accent" }), Text("Next alarm", { style: "caption", color: "accent" })),
      Spacer(),
      Text(t ? t.hm : "None", { style: "display", maxLines: 1 }),
      Text(t ? (t.date === ctx.time.date ? "Today" : t.weekdayName) : "No alarm set", { style: "caption", color: "muted" }),
      Row({ gap: 4, align: "center" },
        Icon(dnd ? "moon" : ringer === "silent" ? "lock" : "bell", { size: 12, color: "muted" }),
        Text(dnd ? "Do Not Disturb" : ringer === "vibrate" ? "Vibrate" : ringer === "silent" ? "Silent" : "Ringer on", { style: "label", color: "muted" })));
  },
  timeline(ctx) {
    const next = ctx.system.alarm && ctx.system.alarm.next;
    return next ? [next + 60000] : [];
  },
});

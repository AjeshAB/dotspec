// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "New year countdown",
  sizes: ["small"],
  theme: { bg: "#1B1035", fg: "#FFFFFF", accent: "#FFC857", muted: "#9F8FD0", radius: 26 },
  render(ctx) {
    return Column(
      { align: "start" },
      Modifier.padding(16),
      Icon("sparkle", { size: 22, color: "accent" }),
      Spacer(),
      Text(String(Math.max(0, ctx.daysUntil("2027-01-01"))), { style: "display", maxLines: 1 }),
      Text("days to " + "New Year", { style: "caption", color: "muted" }),
    );
  },
});

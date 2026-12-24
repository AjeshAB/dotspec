// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Battery bar",
  sizes: ["medium"],
  uses: ["battery"],
  theme: { bg: "#ECFDF5", fg: "#064E3B", accent: "#10B981", muted: "#A7F3D0", radius: 24 },
  render(ctx) {
    const bat = () => ctx.system.battery || { level: "--", fraction: 0, charging: false };
    return Column(
      { gap: 10, arrange: "center" },
      Modifier.padding(16),
      Row(
        { gap: 8, align: "center" },
        Icon("bolt", { size: 20, color: "accent" }),
        Text("Battery", { style: "title", maxLines: 1 }),
        Spacer(),
        Text(bat().level + "%", { style: "headline", maxLines: 1 }),
      ),
      Progress(bat().fraction, { kind: "bar", thickness: 14 }, Modifier.fillMaxWidth()),
      Text(String((bat().charging ? "Charging" : "")), { style: "caption", maxLines: 1 }),
    );
  },
});

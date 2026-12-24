// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Arc gauge",
  sizes: ["small"],
  uses: ["battery"],
  theme: { bg: "#0E1A14", fg: "#E8F5EC", accent: "#7CE0A3", muted: "#24382C", radius: 28 },
  render(ctx) {
    const bat = () => ctx.system.battery || { level: "--", fraction: 0, charging: false };
    return Box(
      { align: "center" },
      Modifier.padding(12),
      Progress(bat().fraction, { kind: "arc", size: 124, thickness: 12 }),
      Column(
        { align: "center" },
        Icon("bolt", { size: 18, color: "accent" }),
        Text(bat().level + "%", { style: "headline", align: "center", maxLines: 1, weight: "bold" }),
        Text("Battery", { style: "caption", color: "#8FB39C", align: "center", maxLines: 1 }),
      ),
    );
  },
});

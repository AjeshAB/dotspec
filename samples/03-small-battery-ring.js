// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Battery ring",
  sizes: ["small"],
  uses: ["battery"],
  theme: { bg: "#111827", fg: "#F9FAFB", accent: "#34D399", muted: "#374151", radius: 24 },
  render(ctx) {
    const bat = () => ctx.system.battery || { level: "--", fraction: 0, charging: false };
    return Column(
      { gap: 8, align: "center", arrange: "center" },
      Modifier.padding(14),
      Box(
        { align: "center" },
        Progress(bat().fraction, { kind: "ring", size: 96, thickness: 10 }),
        Column(
          { align: "center" },
          Icon("battery", { size: 18, color: "accent" }),
          Text(bat().level + "%", { style: "title", align: "center", maxLines: 1 }),
        ),
      ),
      Text(String((bat().charging ? "Charging" : "")), { style: "caption", color: "muted", align: "center", maxLines: 1 }),
    );
  },
});

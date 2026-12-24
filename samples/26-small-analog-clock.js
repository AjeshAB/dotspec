// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Analog clock",
  sizes: ["small"],
  theme: { bg: "#0C0C0E", fg: "#F5F5F5", accent: "#FF9F0A", muted: "#5A5A60", radius: 28, pill: true },
  render(ctx) {
    return Box(
      { align: "center" },
      Modifier.padding(10),
      AnalogClock({ size: 132, face: "#18181B", hands: "fg", accent: "accent", ticks: "minutes" }),
    );
  },
});

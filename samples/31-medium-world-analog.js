// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "World analog",
  sizes: ["medium"],
  theme: { bg: "#F4F1EA", fg: "#1C1B19", accent: "#E4572E", muted: "#B8B2A6", radius: 24 },
  render(ctx) {
    return Row(
      { align: "center", arrange: "center" },
      Modifier.padding(14),
      Column(
        { gap: 6, align: "center" },
        Modifier.weight(1),
        AnalogClock({ size: 64, face: "#FFFFFF" }),
        Text("Here", { style: "caption", align: "center", maxLines: 1, weight: "semibold" }),
      ),
      Column(
        { gap: 6, align: "center" },
        Modifier.weight(1),
        AnalogClock({ size: 64, face: "#FFFFFF", zone: "Asia/Dubai" }),
        Text("Dubai", { style: "caption", align: "center", maxLines: 1, weight: "semibold" }),
      ),
      Column(
        { gap: 6, align: "center" },
        Modifier.weight(1),
        AnalogClock({ size: 64, face: "#FFFFFF", zone: "Europe/London" }),
        Text("London", { style: "caption", align: "center", maxLines: 1, weight: "semibold" }),
      ),
      Column(
        { gap: 6, align: "center" },
        Modifier.weight(1),
        AnalogClock({ size: 64, face: "#FFFFFF", zone: "America/New_York" }),
        Text("New York", { style: "caption", align: "center", maxLines: 1, weight: "semibold" }),
      ),
    );
  },
});

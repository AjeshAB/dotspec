// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Heart rate",
  sizes: ["medium"],
  theme: { bg: "#111111", fg: "#FFFFFF", accent: "#FF5A36", muted: "#3A3A3A", radius: 24 },
  render(ctx) {
    return Column(
      { gap: 6 },
      Modifier.padding(16),
      Row(
        { gap: 6, align: "center" },
        Modifier.fillMaxWidth(),
        Icon("heart", { size: 16, color: "accent" }),
        Text("Heart rate", { style: "caption", color: "#A3A3A3", maxLines: 1 }),
        Spacer(),
        Text("Today", { style: "caption", color: "#A3A3A3", maxLines: 1 }),
      ),
      Row(
        { gap: 4, align: "end" },
        Text("72", { maxLines: 1, weight: "bold", size: 32 }),
        Text("bpm", { style: "caption", color: "#A3A3A3", maxLines: 1 }),
      ),
      Chart([58,62,66,71,92,84,76,72,69,74,80,72,68,64,70,75], { kind: "bar", highlight: 4, height: 44, gap: 4, radius: 3 }),
    );
  },
});

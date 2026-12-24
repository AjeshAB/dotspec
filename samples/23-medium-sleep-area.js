// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Sleep area",
  sizes: ["medium"],
  theme: { bg: "#14121F", fg: "#F2F0FF", accent: "#8B7CF6", muted: "#6E6A86", radius: 24 },
  render(ctx) {
    return Column(
      { gap: 6 },
      Modifier.padding(16),
      Row(
        { gap: 6, align: "center" },
        Modifier.fillMaxWidth(),
        Icon("bed", { size: 16, color: "accent" }),
        Text("Sleep this week", { style: "caption", color: "muted", maxLines: 1 }),
        Spacer(),
        Text("7h 12m avg", { style: "caption", maxLines: 1, weight: "semibold" }),
      ),
      Chart([6.5,7.2,5.8,8.1,7.4,6.9,7.7], { kind: "area", max: 9, height: 62, thickness: 2 }),
      Row(
        Modifier.fillMaxWidth(),
        Text("M", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
        Text("T", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
        Text("W", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
        Text("T", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
        Text("F", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
        Text("S", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
        Text("S", { style: "caption", color: "muted", align: "center", maxLines: 1 }, Modifier.weight(1)),
      ),
    );
  },
});

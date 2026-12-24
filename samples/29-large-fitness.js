// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Fitness",
  sizes: ["large"],
  theme: { bg: "#0B0B0C", fg: "#FAFAFA", accent: "#C6F432", muted: "#2A2A2D", radius: 28 },
  render(ctx) {
    return Column(
      { gap: 10 },
      Modifier.padding(14),
      Row(
        { gap: 10 },
        Modifier.fillMaxWidth(),
        Column(
          { gap: 8 },
          Modifier.padding(12).background("#18181B").cornerRadius(20).weight(1),
          Text("Gym streak", { style: "caption", color: "#A1A1AA", maxLines: 1 }),
          Grid({ rows: 4, cols: 7, values: [1,1,0,1,1,0.5,0,1,1,1,0,1,1,0,0.5,1,1,1,1,0,1,1,1,0.5,1,1,0,0], cell: 12, gap: 4, shape: "square" }),
          Text("21 days", { style: "body", maxLines: 1, weight: "bold" }),
        ),
        Column(
          { gap: 8, align: "center" },
          Modifier.padding(12).background("#18181B").cornerRadius(20).weight(1),
          Text("Steps", { style: "caption", color: "#A1A1AA", maxLines: 1 }),
          Box(
            { align: "center" },
            Progress(0.72, { kind: "ring", size: 72, thickness: 8, segments: 20 }),
            Text("7.2k", { style: "body", maxLines: 1, weight: "bold" }),
          ),
        ),
      ),
      Column(
        { gap: 6 },
        Modifier.padding(12).background("#18181B").cornerRadius(20).fillMaxWidth(),
        Row(
          { align: "center" },
          Modifier.fillMaxWidth(),
          Icon("heart", { size: 14, color: "accent" }),
          Text(" Heart rate", { style: "caption", color: "#A1A1AA", maxLines: 1 }),
          Spacer(),
          Text("72 bpm", { style: "caption", maxLines: 1, weight: "bold" }),
        ),
        Chart([3,5,4,6,8,7,9,12,10,8,6,7,9,11,7,5], { kind: "bar", highlight: 13, height: 48, gap: 3, radius: 3 }),
      ),
      Spacer(),
      Row(
        { gap: 6, align: "center" },
        Image("friend1", { width: 26, height: 26, pill: true }),
        Image("friend2", { width: 26, height: 26, pill: true }),
        Image("friend3", { width: 26, height: 26, pill: true }),
        Text("3 friends worked out today", { style: "caption", color: "#A1A1AA", maxLines: 1 }),
      ),
    );
  },
});

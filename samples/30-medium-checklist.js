// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Checklist",
  sizes: ["medium"],
  theme: { bg: "#F7F7F5", fg: "#18181B", accent: "#2563EB", muted: "#A1A1AA", radius: 24 },
  render(ctx) {
    return Column(
      { gap: 5 },
      Modifier.padding(14),
      Row(
        { align: "center" },
        Modifier.fillMaxWidth(),
        Text("Today", { style: "title", maxLines: 1, weight: "bold" }),
        Spacer(),
        Row(
          Modifier.padding({ top: 3, bottom: 3, start: 8, end: 8 }).background("#2563EB1F").pill(),
          Text("2 of 4 done", { style: "label", color: "accent", maxLines: 1 }),
        ),
      ),
      Row(
        { gap: 8, align: "center" },
        Icon("check_circle", { size: 16, color: "accent" }),
        Text("Morning run", { style: "body", color: "muted", maxLines: 1, strike: true }),
      ),
      Row(
        { gap: 8, align: "center" },
        Icon("check_circle", { size: 16, color: "accent" }),
        Text("Reply to Meera", { style: "body", color: "muted", maxLines: 1, strike: true }),
      ),
      Row(
        { gap: 8, align: "center" },
        Icon("circle", { size: 16, color: "muted" }),
        Text("Book flights", { style: "body", maxLines: 1 }),
      ),
      Row(
        { gap: 8, align: "center" },
        Icon("circle", { size: 16, color: "muted" }),
        Text("Gym at 6", { style: "body", maxLines: 1 }),
      ),
      Progress(0.5, { kind: "bar", track: "#E4E4E7", thickness: 5, segments: 4 }, Modifier.fillMaxWidth()),
    );
  },
});

// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Tap actions",
  sizes: ["medium"],
  theme: { bg: "#FFFFFF", fg: "#111111", accent: "#1DB954", muted: "#8A8A8A", radius: 22 },
  render(ctx) {
    return Row(
      Modifier.clickable(sheet({ title: "Trip to " + "Goa", text: Math.max(0, ctx.daysUntil("2027-03-14")) + " days to go", rows: [{ label: "Date", value: "14 Mar" }] })),
      { gap: 10, align: "center" },
      Modifier.padding(14),
      Column(
        { gap: 2 },
        Modifier.weight(1),
        Text(Math.max(0, ctx.daysUntil("2027-03-14")) + " days", { style: "headline", weight: "bold" }),
        Text("until " + "Goa", { style: "caption", color: "muted" }),
      ),
      Column(
        Modifier.padding(10).background("accent").pill().clickable(openApp({ android: "com.spotify.music", ios: "spotify", title: "Spotify" })),
        Icon("music", { size: 20, color: "bg" }),
      ),
    );
  },
});

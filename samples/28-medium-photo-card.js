// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Photo card",
  sizes: ["medium"],
  uses: ["weather"],
  theme: { bg: "#1F2937", fg: "#FFFFFF", accent: "#FBBF24", muted: "#D1D5DB", radius: 24 },
  render(ctx) {
    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);
    return Box(
      { align: "bottom_start" },
      Image("photo", { scrim: "#00000059" }, Modifier.fillMaxSize()),
      Column(
        { gap: 2 },
        Modifier.padding(16),
        Row(
          { gap: 4, align: "center" },
          Icon("pin", { size: 14, color: "accent" }),
          Text(String(wx("place", "")), { style: "caption", maxLines: 1, weight: "semibold" }),
        ),
        Text(wx("temp", "--") + "°", { maxLines: 1, weight: "light", size: 40 }),
        Text(wx("condition", "") + " · H " + wx("high", "--") + "° L " + wx("low", "--") + "°", { style: "caption", color: "muted", maxLines: 1 }),
      ),
    );
  },
});

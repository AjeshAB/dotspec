// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Weather",
  sizes: ["small"],
  uses: ["weather"],
  theme: { bg: "#2563EB", fg: "#FFFFFF", accent: "#FDE68A", muted: "#BFDBFE", radius: 24 },
  render(ctx) {
    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);
    return Column(
      Modifier.padding(16),
      Text(String(wx("place", "")), { style: "caption", color: "muted", maxLines: 1 }),
      Text(wx("temp", "--") + "°", { style: "display", maxLines: 1 }),
      Spacer(),
      Icon(wx("icon", "cloud"), { size: 22, color: "accent" }),
      Text(String(wx("condition", "")), { style: "caption", maxLines: 1 }),
    );
  },
});

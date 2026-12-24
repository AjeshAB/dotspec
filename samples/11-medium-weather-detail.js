// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Weather detail",
  sizes: ["medium"],
  uses: ["weather"],
  theme: { bg: "#0B1C2C", fg: "#E6F1FB", accent: "#7DD3FC", muted: "#5B7A96", radius: 24 },
  render(ctx) {
    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);
    return Row(
      { gap: 14, align: "center" },
      Modifier.padding(16),
      Icon(wx("icon", "cloud"), { size: 56, color: "accent" }),
      Column(
        Modifier.weight(1),
        Text(wx("temp", "--") + "°", { style: "display", maxLines: 1 }),
        Text(String(wx("condition", "")), { style: "body", maxLines: 1 }),
      ),
      Column(
        { gap: 4, align: "end" },
        Row(
          { gap: 4 },
          Icon("pin", { size: 14, color: "muted" }),
          Text(String(wx("place", "")), { style: "caption", color: "muted", maxLines: 1 }),
        ),
        Text("H " + wx("high", "--") + "°  L " + wx("low", "--") + "°", { style: "caption", maxLines: 1 }),
      ),
    );
  },
});

// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Quote",
  sizes: ["medium"],
  uses: ["quote"],
  theme: { bg: "#FDF6E3", fg: "#3B3024", accent: "#B45309", muted: "#A8977E", font: "serif", radius: 22 },
  render(ctx) {
    return Column(
      { gap: 8, arrange: "center" },
      Modifier.padding(18),
      Text("“" + ((ctx.quote && ctx.quote.text) || "") + "”", { style: "title", maxLines: 3 }),
      Row(
        { gap: 8 },
        Divider({ thickness: 2, color: "accent", length: 20, fill: false }),
        Text(String(((ctx.quote && ctx.quote.author) || "")), { style: "caption", color: "accent", maxLines: 1 }),
      ),
    );
  },
});

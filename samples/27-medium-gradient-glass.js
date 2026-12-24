// Converted from the DotWidget JSON sample of the same name.
widget({
  name: "Gradient glass",
  sizes: ["medium"],
  uses: ["weather"],
  theme: { bg: "#5B4BFF", fg: "#FFFFFF", accent: "#FFE066", muted: "#E0DCFF", radius: 26 },
  render(ctx) {
    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);
    return Column(
      { gap: 6 },
      Modifier.padding(16).background(Gradient(["#5B4BFF","#D946A8","#FF8A4C"], 135)),
      Row(
        { align: "center" },
        Modifier.fillMaxWidth(),
        Text(Names.en.weekday[ctx.time.weekday - 1] + ", " + ctx.time.day + " " + ctx.time.monthShort, { style: "body", maxLines: 1, weight: "semibold" }),
        Spacer(),
        Row(
          { gap: 4, align: "center" },
          Modifier.padding({ top: 4, bottom: 4, start: 10, end: 10 }).background("#FFFFFF33").pill(),
          Icon(wx("icon", "cloud"), { size: 14 }),
          Text(wx("temp", "--") + "°", { style: "caption", maxLines: 1 }),
        ),
      ),
      TextClock({ format: "{hm}", maxLines: 1, weight: "thin", size: 48 }),
      Row(
        { gap: 8 },
        Row(
          { gap: 5, align: "center" },
          Modifier.padding({ top: 5, bottom: 5, start: 10, end: 12 }).background("#FFFFFF26").pill().border(1, "#FFFFFF4D"),
          Icon("bell", { size: 14 }),
          Text("3", { style: "caption", maxLines: 1, weight: "bold" }),
        ),
        Row(
          { gap: 5, align: "center" },
          Modifier.padding({ top: 5, bottom: 5, start: 10, end: 12 }).background("#FFFFFF26").pill().border(1, "#FFFFFF4D"),
          Icon("mail", { size: 14 }),
          Text("12", { style: "caption", maxLines: 1, weight: "bold" }),
        ),
        Row(
          { gap: 5, align: "center" },
          Modifier.padding({ top: 5, bottom: 5, start: 10, end: 12 }).background("#FFFFFF26").pill().border(1, "#FFFFFF4D"),
          Icon("flame", { size: 14, color: "accent" }),
          Text("8", { style: "caption", maxLines: 1, weight: "bold" }),
        ),
      ),
    );
  },
});

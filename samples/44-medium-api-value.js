// One number from any JSON API, set up without code: the address, a key if it needs one, and
// the path to the value in its response, like "data.price" or "items[0].count". The key stays
// on the phone and is never published with the widget.
widget({
  name: "API value",
  description: "Shows one value from any JSON API.",
  sizes: ["small", "medium"],
  refresh: 30,
  params: {
    title: Param.text("My API", { label: "Title", max: 24 }),
    apiUrl: Param.url("", { label: "API address", help: "An https address that answers with JSON." }),
    path: Param.text("", { label: "Value path", max: 120, help: "Where the value is in the response, like data.price or items[0].count. Add | sum to add up a list." }),
    auth: Param.choice("bearer", [
      { value: "bearer", label: "Authorization: Bearer" },
      { value: "x-api-key", label: "x-api-key" },
      { value: "none", label: "No key" },
    ], { label: "Key goes in" }),
    apiKey: Param.secret("", { label: "API key", help: "Kept on this phone only." }),
    prefix: Param.text("", { label: "Before the value", max: 4 }),
    suffix: Param.text("", { label: "After the value", max: 8 }),
    decimals: Param.number(0, { label: "Decimals", min: 0, max: 4 }),
    accent: Param.color("#38BDF8", { label: "Accent" }),
  },
  theme: (ctx) => ({ bg: "#0B1120", fg: "#F8FAFC", accent: ctx.params.accent, muted: "#94A3B8" }),
  api(ctx) {
    const p = ctx.params;
    const headers = { Accept: "application/json" };
    if (p.auth === "bearer" && p.apiKey) headers.Authorization = "Bearer " + p.apiKey;
    if (p.auth === "x-api-key" && p.apiKey) headers["x-api-key"] = p.apiKey;
    return { url: p.apiUrl, headers, pick: p.path || null };
  },
  render(ctx) {
    const p = ctx.params;
    const a = ctx.api;
    const v = a.data;
    let shown = "--";
    if (typeof v === "number") shown = p.prefix + formatNumber(v, p.decimals) + p.suffix;
    else if (typeof v === "string" || typeof v === "boolean") shown = p.prefix + String(v) + p.suffix;
    else if (v !== null && v !== undefined) shown = "Set the value path";
    const mins = a.at ? Math.round((ctx.now - a.at) / 60000) : 0;
    const status = !p.apiUrl ? "Add an API address in settings"
      : a.loading ? "Waiting for the first refresh"
      : a.error ? a.error
      : mins < 1 ? "Updated just now" : "Updated " + mins + " min ago";
    const head = Row({ gap: 6, align: "center" },
      Dot({ size: 8, color: a.error ? "#F97316" : "accent" }),
      Text(p.title, { style: "caption", color: "muted", maxLines: 1 }));
    const value = Text(shown, { style: ctx.size === "small" ? "headline" : "display", weight: "bold", maxLines: 1 });
    const foot = Text(status, { style: "label", color: a.error ? "#F97316" : "muted", maxLines: 2 });
    return Column({ gap: 4 }, Modifier.padding(16), head, Spacer(), value, foot);
  },
});

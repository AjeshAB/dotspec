// A price that comes from the internet. Widgets may only fetch from the hosts they list, and
// the app shows that list before anyone adds the widget.
widget({
  name: "Bitcoin price",
  sizes: ["small", "medium"],
  hosts: ["api.coingecko.com"],
  refresh: 30,
  params: {
    currency: Param.choice("inr", [{ value: "inr", label: "Rupees" }, { value: "usd", label: "Dollars" }, { value: "eur", label: "Euros" }], { label: "Currency" }),
  },
  theme: { bg: "#111111", fg: "#FAFAFA", accent: "#F7931A", muted: "#737373" },
  initialState: { price: null, change: null, history: [], at: 0 },
  async load(ctx) {
    const cur = ctx.params.currency;
    const r = await fetch("https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=" + cur + "&include_24hr_change=true");
    if (!r.ok) return;
    const j = await r.json();
    const b = j.bitcoin || {};
    if (typeof b[cur] !== "number") return;
    const s = ctx.state;
    s.price = b[cur];
    s.change = b[cur + "_24h_change"];
    s.history = (s.history || []).concat([b[cur]]).slice(-24);
    s.at = ctx.now;
  },
  render(ctx) {
    const s = ctx.state;
    const sign = { inr: "₹", usd: "$", eur: "€" }[ctx.params.currency];
    const price = s.price === null ? "--" : sign + formatNumber(s.price);
    const up = (s.change || 0) >= 0;
    const change = s.change === null ? "Waiting for a price" : (up ? "▲ " : "▼ ") + Math.abs(s.change).toFixed(1) + "% today";
    const head = Column({ gap: 2 },
      Text("Bitcoin", { style: "caption", color: "accent" }),
      Text(price, { style: "headline", weight: "bold", maxLines: 1 }),
      Text(change, { style: "caption", color: up ? "#22C55E" : "#EF4444", maxLines: 1 }));
    if (ctx.size === "small" || (s.history || []).length < 2) return Column(Modifier.padding(16), Spacer(), head);
    return Row({ gap: 12, align: "center" }, Modifier.padding(16), head, Chart(s.history, { kind: "area", height: 64 }, Modifier.weight(1)));
  },
});

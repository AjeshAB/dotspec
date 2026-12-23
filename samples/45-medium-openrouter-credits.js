// OpenRouter credits: what this key has spent and what is left, from GET /api/v1/key. The key
// stays on the phone; any OpenRouter key works, it needs no special rights.
widget({
  name: "OpenRouter credits",
  description: "Credits used and left on an OpenRouter key.",
  sizes: ["small", "medium"],
  refresh: 30,
  params: {
    apiKey: Param.secret("", { label: "OpenRouter key", help: "Starts with sk-or-. Kept on this phone only." }),
    accent: Param.color("#A78BFA", { label: "Accent" }),
  },
  theme: (ctx) => ({ bg: "#100B1F", fg: "#FAFAFA", accent: ctx.params.accent, muted: "#A1A1AA" }),
  api: {
    url: "https://openrouter.ai/api/v1/key",
    headers: { Authorization: "Bearer {apiKey}" },
    pick: {
      label: "data.label",
      used: "data.usage",
      today: "data.usage_daily",
      month: "data.usage_monthly",
      limit: "data.limit",
      left: "data.limit_remaining",
    },
  },
  render(ctx) {
    const a = ctx.api;
    const d = a.data || {};
    const money = (v) => (typeof v === "number" ? "$" + formatNumber(v, 2) : "--");
    const hasLimit = typeof d.limit === "number" && d.limit > 0;
    const big = hasLimit ? money(d.left) : money(d.month);
    const caption = hasLimit ? "left of " + money(d.limit) : "spent this month";
    const status = a.error ? a.error : a.loading ? "Add your key in settings" : "Today " + money(d.today) + " · all time " + money(d.used);
    const head = Row({ gap: 6, align: "center" }, Icon("bolt", { size: 16, color: "accent" }),
      Text("OpenRouter", { style: "caption", color: "muted", maxLines: 1 }));
    const main = Column({ gap: 2 },
      Text(big, { style: "headline", weight: "bold", maxLines: 1 }),
      Text(caption, { style: "caption", color: "muted", maxLines: 1 }));
    const bar = hasLimit ? ProgressBar(Math.max(0, Math.min(1, 1 - d.left / d.limit)), { color: "accent", thickness: 6 }) : null;
    const foot = Text(status, { style: "label", color: a.error ? "#F97316" : "muted", maxLines: 2 });
    if (ctx.size === "small") return Column({ gap: 6 }, Modifier.padding(16), head, Spacer(), main, bar, foot);
    return Column({ gap: 8 }, Modifier.padding(18), head, Spacer(), main, bar, foot);
  },
});

// Claude API spend this month, from Anthropic's Usage and Cost Analytics API. It needs an Admin
// API key (sk-ant-admin...) from a Claude Console organization, kept on the phone. The data
// lands within about 4 hours, so today's spend shows up later in the day. A Claude.ai Pro or Max
// plan has no API for its usage limits, so this is for API spend only.
widget({
  name: "Claude API spend",
  description: "This month's Claude API cost against a budget.",
  sizes: ["small", "medium"],
  refresh: 60,
  params: {
    adminKey: Param.secret("", { label: "Admin API key", help: "An sk-ant-admin key from the Claude Console. Kept on this phone only." }),
    budget: Param.number(100, { label: "Monthly budget (USD)", min: 0, max: 100000, step: 10 }),
    accent: Param.color("#D97757", { label: "Accent" }),
  },
  theme: (ctx) => ({ bg: "#1F1A17", fg: "#FAF9F5", accent: ctx.params.accent, muted: "#B0AEA5" }),
  api: {
    url: "https://api.anthropic.com/v1/organizations/analytics/cost",
    query: { starting_at: "{monthStart}" },
    headers: {
      "x-api-key": "{adminKey}",
      "anthropic-version": "2026-10-21",
      "anthropic-beta": "analytics-usage-cost-2026-08-24",
    },
    // Amounts are cents, as decimal strings.
    pick: { cents: "data[*].cost.amount | sum", requests: "data[*].cost.requests | sum", refreshed: "data_refreshed_at" },
  },
  render(ctx) {
    const a = ctx.api;
    const d = a.data || {};
    const spent = typeof d.cents === "number" ? d.cents / 100 : null;
    const budget = ctx.params.budget;
    const share = spent !== null && budget > 0 ? Math.min(1, spent / budget) : 0;
    const over = spent !== null && budget > 0 && spent > budget;
    const big = spent === null ? "--" : "$" + formatNumber(spent, 2);
    const caption = budget > 0 ? "of $" + formatNumber(budget) + " this month" : "this month";
    const status = a.error ? a.error : a.loading ? "Add your admin key in settings"
      : typeof d.requests === "number" ? formatNumber(d.requests) + " requests" : "Claude API";
    const head = Row({ gap: 6, align: "center" }, Icon("sparkle", { size: 16, color: "accent" }),
      Text("Claude API", { style: "caption", color: "muted", maxLines: 1 }));
    const main = Column({ gap: 2 },
      Text(big, { style: "headline", weight: "bold", maxLines: 1 }),
      Text(caption, { style: "caption", color: "muted", maxLines: 1 }));
    const bar = budget > 0 ? ProgressBar(share, { color: over ? "#EF4444" : "accent", thickness: 6 }) : null;
    const foot = Text(status, { style: "label", color: a.error ? "#F97316" : "muted", maxLines: 2 });
    return Column({ gap: 6 }, Modifier.padding(ctx.size === "small" ? 16 : 18), head, Spacer(), main, bar, foot);
  },
});

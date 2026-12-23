// OpenAI API spend this month, from the organization Costs API (GET /v1/organization/costs).
// It needs an OpenAI Admin key, kept on the phone. Costs come in daily buckets, so this adds up
// every bucket since the 1st (UTC). ChatGPT Plus and Pro have no API for their usage limits, so
// this is for API spend only.
widget({
  name: "OpenAI API spend",
  description: "This month's OpenAI API cost against a budget.",
  sizes: ["small", "medium"],
  refresh: 60,
  params: {
    adminKey: Param.secret("", { label: "OpenAI admin key", help: "An admin key from the OpenAI platform settings. Kept on this phone only." }),
    budget: Param.number(100, { label: "Monthly budget (USD)", min: 0, max: 100000, step: 10 }),
    accent: Param.color("#10A37F", { label: "Accent" }),
  },
  theme: (ctx) => ({ bg: "#0D0D0D", fg: "#FFFFFF", accent: ctx.params.accent, muted: "#A3A3A3" }),
  api: {
    url: "https://api.openai.com/v1/organization/costs",
    query: { start_time: "{monthStartUnix}", bucket_width: "1d", limit: "31" },
    headers: { Authorization: "Bearer {adminKey}" },
    pick: { spent: "data[*].results[*].amount.value | sum", today: "data[-1].results[*].amount.value | sum", currency: "data[*].results[*].amount.currency | first" },
  },
  render(ctx) {
    const a = ctx.api;
    const d = a.data || {};
    const spent = typeof d.spent === "number" ? d.spent : null;
    const budget = ctx.params.budget;
    const share = spent !== null && budget > 0 ? Math.min(1, spent / budget) : 0;
    const over = spent !== null && budget > 0 && spent > budget;
    const big = spent === null ? "--" : "$" + formatNumber(spent, 2);
    const caption = budget > 0 ? "of $" + formatNumber(budget) + " this month" : "this month";
    const status = a.error ? a.error : a.loading ? "Add your admin key in settings"
      : typeof d.today === "number" ? "Today $" + formatNumber(d.today, 2) : "OpenAI API";
    const head = Row({ gap: 6, align: "center" }, Icon("circle", { size: 16, color: "accent" }),
      Text("OpenAI API", { style: "caption", color: "muted", maxLines: 1 }));
    const main = Column({ gap: 2 },
      Text(big, { style: "headline", weight: "bold", maxLines: 1 }),
      Text(caption, { style: "caption", color: "muted", maxLines: 1 }));
    const bar = budget > 0 ? ProgressBar(share, { color: over ? "#EF4444" : "accent", thickness: 6 }) : null;
    const foot = Text(status, { style: "label", color: a.error ? "#F97316" : "muted", maxLines: 2 });
    return Column({ gap: 6 }, Modifier.padding(ctx.size === "small" ? 16 : 18), head, Spacer(), main, bar, foot);
  },
});

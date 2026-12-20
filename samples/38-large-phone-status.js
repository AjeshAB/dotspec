// Everything about the phone at a glance: battery, storage, memory, network and power.
const GB = 1e9;

function line(icon, label, value, fraction, color) {
  return Column({ gap: 4 }, Modifier.fillMaxWidth(),
    Row({ gap: 6, align: "center" }, Modifier.fillMaxWidth(),
      Icon(icon, { size: 14, color: color }),
      Text(label, { style: "caption", color: "muted" }),
      Spacer(),
      Text(value, { style: "caption", weight: "bold", maxLines: 1 })),
    fraction === null ? null : ProgressBar(fraction, { color: color, thickness: 6 }, Modifier.fillMaxWidth()));
}

widget({
  name: "Phone status",
  description: "Battery, storage, memory and network, updated as they change.",
  sizes: ["medium", "large"],
  uses: ["battery", "storage", "memory", "network", "power", "device"],
  params: {
    accent: Param.color("#22C55E", { label: "Accent" }),
    showMemory: Param.toggle(true, { label: "Show memory" }),
  },
  theme: (ctx) => ({ bg: "#0B0B0F", fg: "#F4F4F5", accent: ctx.params.accent, muted: "#71717A" }),
  render(ctx) {
    const sys = ctx.system;
    const b = sys.battery, st = sys.storage, mem = sys.memory, net = sys.network, pw = sys.power;
    const rows = [];
    if (b) rows.push(line(b.charging ? "bolt" : "battery", "Battery", b.level + "%" + (b.charging ? " charging" : ""), b.fraction, b.level <= 15 ? "#EF4444" : "accent"));
    if (st) rows.push(line("home", "Storage", (st.freeBytes / GB).toFixed(1) + " GB free", st.usedFraction, "#38BDF8"));
    if (mem && ctx.params.showMemory && typeof mem.usedFraction === "number") rows.push(line("sparkle", "Memory", Math.round(mem.usedFraction * 100) + "% used", mem.usedFraction, "#A78BFA"));
    if (ctx.size === "large" || rows.length < 3) {
      const kind = net ? (net.connected ? (net.type === "wifi" ? "Wi-Fi" : net.type === "cellular" ? "Mobile data" : net.type) : "Offline") : "Unknown";
      rows.push(line("wifi", "Network", kind + (net && net.metered ? ", metered" : ""), null, "accent"));
    }
    if (ctx.size === "large" && pw) rows.push(line("flame", "Power saver", pw.saver ? "On" : "Off", null, pw.saver ? "#F59E0B" : "muted"));
    return Column({ gap: 10 }, Modifier.padding(16),
      Row({ align: "center" }, Modifier.fillMaxWidth(),
        Text((sys.device && sys.device.model) || "My phone", { style: "title", weight: "bold", maxLines: 1 }),
        Spacer(),
        TextClock({ format: "hm", style: "caption", color: "muted" })),
      rows.slice(0, ctx.size === "large" ? 6 : 3));
  },
});

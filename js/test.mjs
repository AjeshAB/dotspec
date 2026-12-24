#!/usr/bin/env node
// Tests for the parts of the runtime that hosts can't see in a drawn tree: api requests, pick,
// secret and url params and the hosts fetch may reach. Run with `node js/test.mjs`.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { loadWidget } from "./host-node.mjs";

const NOW = Date.UTC(2026, 11, 20, 9, 30);
const input = (extra = {}) => ({ size: "medium", now: NOW, zone: "Asia/Kolkata", params: {}, ...extra });
let passed = 0;
async function test(name, fn) {
  try { await fn(); passed++; console.log("ok   " + name); } catch (e) { console.log("FAIL " + name + "\n     " + (e.stack || e)); process.exitCode = 1; }
}
const sample = (f) => readFileSync(new URL("../samples/" + f, import.meta.url), "utf8");

await test("pick reads paths, wildcards, negative indexes and combines", () => {
  const host = loadWidget(`
    const j = { data: { items: [{ n: 1, v: "2.5" }, { n: 2, v: "3" }], "a b": 7 }, rows: [{ c: { amount: "100.5" } }, { c: { amount: "50" } }] };
    globalThis.out = {
      one: pick(j, "data.items[0].n"), last: pick(j, "data.items[-1].n"), all: pick(j, "data.items[*].n"),
      sum: pick(j, "rows[*].c.amount | sum"), count: pick(j, "data.items | count"), quoted: pick(j, 'data["a b"]'),
      missing: pick(j, "data.nope.x", "fb"), proto: pick(j, "data.constructor", "none"), root: pick(j, "$.data.items.length"),
      max: pick(j, "data.items[*].v | max"),
    };
    widget({ render() { return Text(JSON.stringify(globalThis.out)); } });`);
  const r = host.render(input());
  const text = r.spec.root.children[0].value;
  const out = JSON.parse(text);
  assert.deepEqual(out, { one: 1, last: 2, all: [1, 2], sum: 150.5, count: 2, quoted: 7, missing: "fb", proto: "none", root: 2, max: 3 });
});

await test("api fills params and times, sends headers and keeps the picked response", async () => {
  const calls = [];
  const w = loadWidget(sample("46-medium-claude-api-spend.js"), {
    fetchImpl: async (url, opts) => { calls.push({ url, opts }); return { status: 200, body: JSON.stringify({ data: [{ cost: { amount: "1234.5", requests: 10 } }, { cost: { amount: "100", requests: 2 } }], data_refreshed_at: "2026-12-20T06:00:00Z" }) }; },
  });
  const info = w.inspect();
  assert.equal(info.hasApi, true);
  assert.equal(info.hasLoad, true);
  assert.deepEqual(info.hosts, ["api.anthropic.com"]);
  assert.equal(info.params[0].secret, true);
  assert.equal(info.params[0].default, "");
  const r = await w.load(input({ params: { adminKey: "sk-ant-admin-test" } }));
  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, "https://api.anthropic.com/v1/organizations/analytics/cost?starting_at=2026-12-01T00%3A00%3A00Z");
  assert.equal(calls[0].opts.method, "GET");
  assert.equal(calls[0].opts.headers["x-api-key"], "sk-ant-admin-test");
  assert.equal(calls[0].opts.headers["anthropic-beta"], "analytics-usage-cost-2026-08-24");
  assert.deepEqual(r.state.__api.data, { cents: 1334.5, requests: 12, refreshed: "2026-12-20T06:00:00Z" });
  assert.equal(r.state.__api.ok, true);
  const tree = JSON.stringify(w.render(input({ state: r.state, params: { adminKey: "sk-ant-admin-test" } })).spec);
  assert.match(tree, /\$13\.35/);
});

await test("a failed refresh keeps the last data and says why", async () => {
  let fail = false;
  const w = loadWidget(sample("45-medium-openrouter-credits.js"), {
    fetchImpl: async () => fail ? { status: 401, body: JSON.stringify({ error: { message: "No auth credentials found" } }) }
      : { status: 200, body: JSON.stringify({ data: { usage: 12.5, usage_daily: 1, usage_monthly: 4, limit: 20, limit_remaining: 7.5 } }) },
  });
  const params = { apiKey: "sk-or-v1-abc" };
  const first = await w.load(input({ params }));
  fail = true;
  const second = await w.load(input({ params, state: first.state, now: NOW + 3600000 }));
  assert.equal(second.state.__api.ok, false);
  assert.equal(second.state.__api.data.left, 7.5);
  assert.equal(second.state.__api.at, NOW);
  assert.match(second.state.__api.error, /401.*No auth credentials/);
});

await test("an empty key asks for settings instead of calling the API", async () => {
  let called = false;
  const w = loadWidget(sample("45-medium-openrouter-credits.js"), { fetchImpl: async () => { called = true; return { status: 200, body: "{}" }; } });
  const r = await w.load(input());
  assert.equal(called, false);
  assert.match(r.state.__api.error, /Fill in OpenRouter key/);
});

await test("a Param.url's host may be fetched; others may not", async () => {
  const urls = [];
  const w = loadWidget(sample("44-medium-api-value.js"), { fetchImpl: async (url) => { urls.push(url); return { status: 200, body: JSON.stringify({ data: { price: 42.4 } }) }; } });
  const r = await w.load(input({ params: { apiUrl: "https://stats.example.org/v1/now?x=1", path: "data.price", apiKey: "k-123456" } }));
  assert.deepEqual(urls, ["https://stats.example.org/v1/now?x=1"]);
  assert.equal(r.state.__api.data, 42.4);
  const bad = await w.load(input({ params: { apiUrl: "https://192.168.1.1/x" } }));
  assert.equal(urls.length, 1);
  assert.match(bad.state.__api.error, /Set the API address/);
  const w2 = loadWidget(`widget({ hosts: ["a.example.com"], initialState: {}, async load(ctx) { try { await fetch("https://b.example.com/"); ctx.state.r = "fetched"; } catch (e) { ctx.state.r = e.message; } }, render() { return Text("x"); } });`, { fetchImpl: async () => ({ status: 200, body: "{}" }) });
  const r2 = await w2.load(input());
  assert.match(r2.state.r, /limited to https/);
});

await test("POST sends a JSON body; GET can't have one", async () => {
  const calls = [];
  const w = loadWidget(`widget({
    params: { token: Param.secret("", { label: "Token" }) },
    api: { url: "https://api.example.com/graphql", method: "POST", headers: { Authorization: "Bearer {token}" }, body: { query: "{ viewer { login } }", day: "{today}" }, pick: { login: "data.viewer.login" } },
    render(ctx) { return Text(ctx.api.get("login", "--")); } });`, { fetchImpl: async (url, opts) => { calls.push(opts); return { status: 200, body: JSON.stringify({ data: { viewer: { login: "ajesh" } } }) }; } });
  assert.deepEqual(w.inspect().hosts, ["api.example.com"]);
  const r = await w.load(input({ params: { token: "t-000111" } }));
  assert.equal(calls[0].method, "POST");
  assert.equal(calls[0].headers["Content-Type"], "application/json");
  assert.deepEqual(JSON.parse(calls[0].body), { query: "{ viewer { login } }", day: "2026-12-20" });
  assert.equal(w.render(input({ state: r.state })).spec.root.children[0].value, "ajesh");
  const g = loadWidget(`widget({ hosts: ["api.example.com"], initialState: {}, async load(ctx) { try { await fetch("https://api.example.com/", { body: "x" }); } catch (e) { ctx.state.e = e.message; } }, render() { return Text("x"); } });`, { fetchImpl: async () => ({ status: 200, body: "{}" }) });
  assert.match((await g.load(input())).state.e, /GET request has no body/);
});

await test("secrets never ship as defaults and are never drawn", async () => {
  const w = loadWidget(`widget({ params: { k: Param.secret("sk-live-123", { label: "Key" }) }, render(ctx) { return Column(Text("key " + ctx.params.k), Text(ctx.params.k)); } });`);
  const info = w.inspect();
  assert.equal(info.params[0].default, "");
  assert.ok(info.warnings.some((x) => /secret's default/.test(x.message)));
  const tree = JSON.stringify(w.render(input({ params: { k: "sk-or-secret-value" } })).spec);
  assert.ok(!tree.includes("sk-or-secret-value"));
  assert.match(tree, /key \u2022\u2022\u2022\u2022/);
});

await test("an action keeps the last API response", async () => {
  const w = loadWidget(`widget({ api: { url: "https://api.example.com/x" }, initialState: { n: 0 },
    actions: { reset() { return { state: { n: 0 } }; } }, render(ctx) { return Text(String(ctx.api.data && ctx.api.data.v)); } });`,
    { fetchImpl: async () => ({ status: 200, body: JSON.stringify({ v: 5 }) }) });
  const r = await w.load(input());
  const a = await w.action(input({ state: r.state, action: "reset" }));
  assert.equal(a.state.__api.data.v, 5);
});

await test("a response too big to keep asks for pick", async () => {
  const big = { rows: Array.from({ length: 4000 }, (_, i) => ({ i, name: "row " + i })) };
  const w = loadWidget(`widget({ api: { url: "https://api.example.com/x" }, render(ctx) { return Text(ctx.api.error || "ok"); } });`,
    { fetchImpl: async () => ({ status: 200, body: JSON.stringify(big) }) });
  const r = await w.load(input());
  assert.match(r.state.__api.error, /api\.pick/);
});

console.log(passed + " passed");

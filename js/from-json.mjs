#!/usr/bin/env node
// Converts old DotWidget JSON widgets to JavaScript widgets.
//   node js/from-json.mjs in.json [out.js]
import vm from "node:vm";
import { readFileSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join, basename } from "node:path";

const here = dirname(fileURLToPath(import.meta.url));
const context = vm.createContext({});
vm.runInContext(readFileSync(join(here, "legacy.js"), "utf8"), context);

export function convert(json, name) {
  return context.__legacy.toJs(json, { name });
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const [input, output] = process.argv.slice(2);
  const name = basename(input).replace(/^\d\d-(small|medium|large)-/, "").replace(/\.json$/, "").split("-").join(" ");
  const r = convert(readFileSync(input, "utf8"), name.charAt(0).toUpperCase() + name.slice(1));
  if (output) writeFileSync(output, r.source); else process.stdout.write(r.source);
  r.notes.forEach((n) => console.error("note: " + n));
}

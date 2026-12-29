import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";

const web = new URL("../org.openhab.binding.bwtperla/src/main/resources/web/", import.meta.url);
const file = (n) => readFileSync(new URL(n, web), "utf8"), en = JSON.parse(file("i18n/en.json")), de = JSON.parse(file("i18n/de.json"));
const code = [...readdirSync(web).filter((n) => /\.(js|html)$/.test(n)), ...readdirSync(new URL("kit/", web)).filter((n) => n.endsWith(".js")).map((n) => `kit/${n}`)].map(file).join("\n");
const blanks = (s) => [...s.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort();

test("both languages have the same texts with the same blanks", () => {
    assert.deepEqual(Object.keys(de), Object.keys(en));
    Object.keys(en).forEach((k) => assert.deepEqual(blanks(de[k]), blanks(en[k]), k));
});

test("every text used exists, and every text is used", () => {
    const used = new Set([...code.matchAll(/\bt\([^)]*?"([\w.]+)"|\bt\("([\w.]+)"|data-(?:text|label)="(\w+)"|text: "(\w+)"|key: "(\w+)"/g)].flatMap((m) => m.slice(1)).filter(Boolean));
    [...used].forEach((k) => assert.ok(k in en || `alert.${k}` in en || k === "alert.", `missing: ${k}`));
    Object.keys(en).filter((k) => !k.startsWith("alert.")).forEach((k) => assert.ok(code.includes(`"${k}"`), `unused: ${k}`));
    [...code.matchAll(/key: "(\w+)"/g)].forEach(([, k]) => assert.ok(en[`alert.${k}`] && en[`alert.${k}.text`], k));
});

test("the shared part knows nothing about water", () => {
    readdirSync(new URL("kit/", web)).forEach((n) => assert.doesNotMatch(file(`kit/${n}`), /water|salt|bwt|solar|\bpv\b/i, n));
});

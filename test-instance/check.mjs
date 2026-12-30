// REST answers of a real openHAB. node check.mjs items|bare|locked <base> [truth.json]
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
const [mode, base, truthFile] = process.argv.slice(2), rest = `${base}/rest/waterdashboard`;
const texts = [], pause = (s) => new Promise((r) => { setTimeout(r, s * 1000); });
const get = async (path) => { const r = await fetch(`${rest}/${path}`), text = await r.text(); texts.push(text); assert.equal(r.status, 200, `${path}: ${text}`); return JSON.parse(text); };
const until = async (what, seconds, test) => {
    let last;
    for (let i = 0; i < seconds; i++) { try { last = await test(); if (last) return last; } catch (e) { last = e.message; } await pause(1); }
    throw new Error(`Timeout: ${what}: ${JSON.stringify(last)}`);
};
const control = (q) => fetch(`http://localhost:9090/control?${q}`);

if (mode === "locked") {
    for (const p of ["info", "live", "days"]) assert.equal((await fetch(`${rest}/${p}`)).status, 401, p);
    assert.equal((await fetch(`${base}/waterdashboard/index.html`)).status, 200);
} else {
    const live = await until("live values", 90, async () => { const w = await get("live"); return w.flow === 420 && w; });
    assert.deepEqual([live.device, live.online, live.hardnessIn, live.hardnessOut, live.saltLevel, live.saltLow], ["bwtperla:device:home", true, 18, 6, 64, false]);
    assert.ok(live.softShare > 0.6 && live.softShare < 0.9, `share ${live.softShare}`);
    assert.ok(live.regenerationCount > 0);
    assert.deepEqual([live.customerService, live.technicianService].map((s) => Math.round((s.next - s.last) / 86400000)), [181, 730]);
    const later = await until("fresh values while the page is open", 25, async () => { const w = await get("live"); return w.updated > live.updated && w; });
    assert.ok(later.updated - live.updated < 20000, `${later.updated - live.updated} ms`);
    if (mode === "items") {
        await until("regenerations", 200, async () => { const w = await get("live"); return w.softShareMeasured && w.regenerationDays >= 1 && w.regenerationDays < 5; });
        const truth = JSON.parse(readFileSync(truthFile)), dates = Object.keys(truth), closed = dates.slice(0, -1);
        const answer = await until("history", 200, async () => { const a = await get("days"); return a.history && !a.reading && closed.every((d) => a.days[d] && !a.days[d].estimated) && a; });
        let worst = 0, sum = 0;
        closed.forEach((d) => {
            const v = answer.days[d], [water, soft, salt, regenerations] = truth[d];
            // rrd4j keeps averages of 15 minutes for older days, so water used around midnight may count for the other day
            const off = Math.abs(v.water - water), allowed = closed.indexOf(d) >= closed.length - 5 ? 8 : 50;
            worst = Math.max(worst, off);
            sum += off;
            assert.ok(off < allowed && Math.abs(v.soft - soft) < allowed, `${d}: ${JSON.stringify(v)} instead of ${truth[d]}`);
            assert.ok(Math.abs(v.salt - salt) < 5 && Math.abs(v.regenerations - regenerations) < 0.1, `${d}: ${JSON.stringify(v)} instead of ${truth[d]}`);
        });
        assert.ok(sum / closed.length < 5, `${sum / closed.length} litres off on average`);
        const admin = { Authorization: `Basic ${Buffer.from("admin:admin").toString("base64")}`, "Content-Type": "application/json" };
        const description = await fetch(`${base}/rest/config-descriptions/ui:waterdashboard`, { headers: { ...admin, "Accept-Language": "de" } });
        const parameters = (await description.json()).parameters;
        assert.equal(parameters.find((p) => p.name === "customerServiceMonths").label, "Monate zwischen Betreiberwartungen");
        assert.equal(parameters.length, 14);
        const saved = await fetch(`${base}/rest/services/org.openhab.waterdashboard/config`, { method: "PUT", headers: admin, body: JSON.stringify({ saltLevel: 70, presenceItem: "Present", "color.light.soft": "#00786b" }) });
        assert.ok(saved.ok, `settings: ${saved.status} ${await saved.text()}`);
        await until("settings", 20, async () => { const w = await get("live"); return w.saltLow && w.colors.light.soft === "#00786b"; });
        const all = (f) => closed.reduce((s, d) => s + f(d), 0), share = all((d) => answer.days[d].water) / all((d) => truth[d][0]);
        assert.ok(Math.abs(share - 1) < 0.002, `total ${share}`);
        closed.forEach((d) => assert.ok(Math.abs(answer.days[d].level - truth[d][4]) < 2, `${d}: level ${answer.days[d].level} instead of ${truth[d][4]}`));
        console.log(`${closed.length} days, ${(sum / closed.length).toFixed(1)} litres off on average, at most ${worst.toFixed(1)}, total ${(100 * share).toFixed(3)} %`);
    } else {
        const answer = await until("tables of the device", 60, async () => { const a = await get("days"); return Object.keys(a.months).length + Object.keys(a.days).length > 0 && a; });
        assert.equal(answer.history, false);
        assert.ok(Object.values(answer.days).every((d) => d.estimated));
    }
    const regenerated = new Date(Date.now() - 60000).toLocaleString("sv-SE", { timeZone: "Europe/Berlin" }), resin = (capacity) => control(`set=${encodeURIComponent(JSON.stringify({ LastRegenerationColumn1: regenerated, CapacityColumn1_ml_dH: capacity }))}`);
    await resin(10000000);
    await until("full resin after a regeneration", 60, async () => (await get("live")).resin === 1);
    await resin(0);
    await until("regeneration", 60, async () => { const w = await get("live"); return w.regenerating?.until - w.regenerating?.since === 63 * 60000; });
    await resin(4500000);
    const used = await until("used resin", 60, async () => { const w = await get("live"); return w.resin === 0.45 && !w.regenerating && w; });
    assert.equal(used.resinLitres, 375);
    assert.ok(used.nextRegeneration.time > Date.now() && used.nextRegeneration.time < Date.now() + 73 * 3600000, JSON.stringify(used.nextRegeneration));
    await control(`set=${encodeURIComponent(JSON.stringify({ RegenerativLevel: 9, RegenerativRemainingDays: 5, HolidayModeStartTime: 1, ShowError: 1, ActiveErrorIDs: "12", BlendedWaterSinceSetup_l: 200000.5 }))}`);
    await until("changed values, with a decimal", 60, async () => { const w = await get("live"); return w.saltLow && w.holiday === 1 && w.errors === "12"; });
    await control("online=0");
    await until("offline", 60, async () => !(await get("live")).online);
    await control("online=1&set={}");
    await until("online again", 60, async () => (await get("live")).online);
    assert.equal((await fetch(`${rest}/live?device=nobody`)).status, 404);
    await get("info");
    texts.forEach((t) => assert.doesNotMatch(t, /secret-code|host\.docker|9090/, "address or login code in an answer"));
}
console.log(`${mode}: ok`);

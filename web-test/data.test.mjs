import { axis, digits } from "../org.openhab.binding.bwtperla/src/main/resources/web/kit/barchart.js";
import test from "node:test";
import assert from "node:assert/strict";
import { ago, regenerated, until, usedBeads } from "../org.openhab.binding.bwtperla/src/main/resources/web/live.js";
import { alerts, bars, holiday, levels, read, sum } from "../org.openhab.binding.bwtperla/src/main/resources/web/data.js";

const answer = {
    days: { "2026-11-30": { water: 400, soft: 300, salt: 600, regenerations: 2 }, "2026-12-01": { water: 100, soft: 80, salt: 0, regenerations: 0 }, "2026-12-02": { water: 130, soft: 100, estimated: true } },
    months: { "2026-02": { water: 2800, soft: 2100, estimated: true } }
};

test("days are added up, unknown salt does not count as zero", () => {
    const s = sum(Object.values(answer.days).map((d) => read(d)));
    assert.deepEqual([s.water, s.soft, s.mixed, s.days], [630, 480, 150, 3]);
    assert.deepEqual([s.salt, s.saltWater, s.partial, s.estimated], [0.6, 500, true, true]);
});

test("a year has its recorded days and the months only the device knows", () => {
    const { list, first } = bars("year", "2026-12-02", answer, "2026-12-02");
    assert.equal(first, "2026-02-01");
    assert.deepEqual(list.map((e) => e.values.water), [0, 2800, 0, 0, 0, 0, 0, 0, 0, 0, 400, 230]);
    assert.equal(list[1].values.days, 28);
    assert.equal(bars("total", "2026-12-02", answer, "2026-12-02").list[0].values.water, 3430);
});

test("weeks begin on the chosen day", () => {
    const { list } = bars("week", "2026-12-02", answer, "2026-12-02");
    assert.deepEqual(list.map((e) => e.day).slice(0, 2), ["2026-11-30", "2026-12-01"]);
});

test("the salt level: the latest one of a period, and its places in the chart", () => {
    const a = { days: { "2026-01-16": { water: 1, level: 50 }, "2026-01-31": { water: 1, level: 40 }, "2026-07-01": { water: 1, level: null }, "2026-07-02": { water: 1, level: 90 } } };
    const year = bars("year", "2026-07-02", a, "2026-07-02").list, all = bars("total", "2026-07-02", a, "2026-07-02").list;
    assert.deepEqual([year[0].values.level, year[1].values.level, year[6].values.level], [40, null, 90]);
    assert.deepEqual(levels("year", year, a).map((p) => [Number(p.at.toFixed(2)), p.level]), [[0.5, 50], [0.98, 40], [6.05, 90]]);
    assert.ok(levels("total", all, a).every((p) => p.at >= 0 && p.at < 1));
    assert.deepEqual(levels("week", bars("week", "2026-07-02", a, "2026-07-02").list, a).map((p) => p.at), [3.5]);
});

test("the last regeneration is told as a time span", () => {
    const now = Date.parse("2026-12-30T10:00:00Z"), before = (h) => ago(now - h * 3600000, now);
    assert.deepEqual([before(0.2), before(5), before(35), before(54)], ["12 minutes ago", "5 hours ago", "35 hours ago", "2 days ago"]);
});

test("if only the whole water is known, nothing is called softened", () => {
    const s = sum([read({ water: 100, soft: null, salt: null })]);
    assert.deepEqual([s.water, s.mixed, s.whole, s.partial], [100, 0, 1, true]);
});

test("holiday mode: off, active, planned", () => {
    const now = Date.parse("2026-12-29T12:00:00Z");
    assert.deepEqual([-1, 0, 1, undefined, now / 1000 - 60].map((v) => holiday(v, now)), [null, null, { active: true }, null, { active: true }]);
    assert.deepEqual(holiday(now / 1000 + 60, now), { from: now + 60000 });
});

test("hints only if there is a reason, faults first", () => {
    assert.deepEqual(alerts({ online: true, problem: 0, holiday: 0, errors: "" }), []);
    const all = alerts({ online: true, problem: 2, errors: "12", saltLow: true, saltLevel: 9, saltDays: 5, holiday: 1, running: { since: 0, litres: 40 } }, 3 * 3600000);
    assert.deepEqual(all.map((a) => a.key), ["running", "problem", "saltLow", "holiday"]);
    assert.equal(all[0].hours, 3);
});

test("every grid line has its own label", () => {
    assert.deepEqual([0.01, 0.05, 0.1, 0.5, 1, 20].map(digits), [2, 2, 1, 1, 0, 0]);
    for (const max of [0.1, 0.33, 0.7, 3, 9, 640]) {
        const { values, step } = axis(0, max), labels = values.map((v) => v.toFixed(digits(step)));
        assert.equal(new Set(labels).size, labels.length, String(labels));
    }
});

test("days to the next maintenance are calendar days", () => {
    const now = Date.parse("2026-12-30T22:30:00Z"), z = "Europe/Berlin"; // 23:30 there
    assert.equal(until(Date.parse("2026-12-31T08:00:00Z"), z, now), "tomorrow");
    assert.equal(until(Date.parse("2027-04-25T08:29:17Z"), z, now), "in 116 days");
    assert.equal(until(Date.parse("2026-12-30T01:00:00Z"), z, now), "today");
});

test("the beads show roughly how much resin is left", () => {
    assert.deepEqual([undefined, 1, 0.99, 0.5, 0.01, 0].map(usedBeads), [0, 0, 1, 11, 21, 22]);
});

test("during a regeneration the resin becomes free again", () => {
    assert.deepEqual([0, 30, 60, 90].map((m) => regenerated({ since: 1000, until: 1000 + 3600000 }, 1000 + m * 60000)), [0, 0.5, 0.99, 0.99]);
    assert.equal(regenerated({}), 0.5);
});

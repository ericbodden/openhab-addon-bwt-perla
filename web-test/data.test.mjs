import test from "node:test";
import assert from "node:assert/strict";
import { alerts, bars, costs, holiday, read, slots, sum } from "../org.openhab.binding.bwtperla/src/main/resources/web/data.js";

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

test("weeks begin on the chosen day, bars lead to the day", () => {
    const { list } = bars("week", "2026-12-02", answer, "2026-12-02");
    assert.deepEqual(list.map((e) => e.day).slice(0, 2), ["2026-11-30", "2026-12-01"]);
    assert.deepEqual(list[0].target, { period: "day", date: "2026-11-30" });
});

test("half hours are split into softened and mixed in, softened is never more than all", () => {
    const list = slots({ water: [0, 10, 5], soft: [0, 7, 6] });
    assert.deepEqual(list.map((e) => [e.values.soft, e.values.mixed]), [[0, 0], [7, 3], [5, 0]]);
    assert.equal(slots({ water: null }), null);
});

test("if only the whole water is known, nothing is called softened", () => {
    const s = sum([read({ water: 100, soft: null, salt: null })]);
    assert.deepEqual([s.water, s.mixed, s.whole, s.partial], [100, 0, 1, true]);
});

test("costs need a price", () => {
    const v = { ...sum([]), water: 2000, salt: 1.5 };
    assert.equal(costs(v, { water: 0, salt: 0, currency: "EUR" }), null);
    assert.equal(costs(v, { water: 5, salt: 0.6, currency: "EUR" }), 10.9);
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

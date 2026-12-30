// Conversions without DOM or network. Water in litres, salt in kilograms.
import { addDays, startOf } from "./kit/periods.js";

/** Shown in the history */
export const PERIODS = ["week", "month", "year", "total"];

const two = (n) => String(n).padStart(2, "0");
const daysIn = (month) => new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5, 7)), 0)).getUTCDate();

const known = (v) => v !== undefined && v !== null;

/** A day or month of the answer. salt: null if it is not known; whole: 1 if the softened part is not known */
export const read = (v, days = 1) => (v ? {
    water: v.water, soft: Math.min(v.soft ?? v.water, v.water), mixed: Math.max(0, v.water - (v.soft ?? v.water)), whole: known(v.soft) ? 0 : 1, days, estimated: Boolean(v.estimated),
    salt: known(v.salt) ? v.salt / 1000 : null, regenerations: v.regenerations ?? null, level: v.level ?? null
} : null);

/** saltWater: water of the days whose salt is known, for the salt per cubic metre; partial: salt is missing for some days */
export const sum = (list) => {
    const s = { water: 0, soft: 0, mixed: 0, salt: 0, regenerations: 0, saltWater: 0, days: 0, whole: 0, level: null, estimated: false, partial: false };
    list.filter(Boolean).forEach((v) => {
        ["water", "soft", "mixed", "days", "whole"].forEach((k) => { s[k] += v[k]; });
        s.level = v.level ?? s.level; // the latest one
        s.estimated ||= v.estimated;
        if (v.salt === null) s.partial = true;
        else { s.salt += v.salt; s.regenerations += v.regenerations || 0; s.saltWater += v.water; }
    });
    return s;
};

/** Bars of a week, month, year or in total: {list: [{day, target, values}], first} */
export const bars = (period, date, answer, today, weekStart = 1) => {
    const days = answer.days || {}, months = answer.months || {};
    const all = [...Object.keys(days), ...Object.keys(months).map((m) => `${m}-01`)].sort();
    const within = (prefix) => sum([...Object.keys(days).filter((d) => d.startsWith(prefix)).map((d) => read(days[d])),
        ...Object.keys(months).filter((m) => m.startsWith(prefix)).map((m) => read(months[m], daysIn(m)))]);
    const list = [], from = startOf(period, date, 0, weekStart);
    if (period === "week" || period === "month") {
        for (let d = from, to = startOf(period, date, 1, weekStart); d < to; d = addDays(d, 1)) list.push({ day: d, values: sum([read(days[d])]) });
    } else if (period === "year") {
        for (let m = 1; m <= 12; m++) {
            const d = `${from.slice(0, 4)}-${two(m)}`;
            list.push({ day: `${d}-01`, target: { period: "month", date: `${d}-01` }, values: within(d) });
        }
    } else {
        const last = Number(today.slice(0, 4));
        for (let y = all.length ? Number(all[0].slice(0, 4)) : last; y <= last; y++) list.push({ day: `${y}-01-01`, target: { period: "year", date: `${y}-01-01` }, values: within(`${y}-`) });
    }
    return { list, first: all[0] || null };
};

/** Salt level of every day: {at, level}; at is the place in the chart, where the first bar goes from 0 to 1 */
export const levels = (period, list, answer) => {
    const width = { week: 10, month: 10, year: 7, total: 4 }[period], places = new Map(list.map((e, i) => [e.day.slice(0, width), i]));
    const share = (d) => {
        const day = Number(d.slice(8)) - 0.5, month = day / daysIn(d);
        return { year: month, total: (Number(d.slice(5, 7)) - 1 + month) / 12 }[period] ?? 0.5;
    };
    return Object.entries(answer.days || {}).filter(([d, v]) => places.has(d.slice(0, width)) && known(v.level)).map(([d, v]) => ({ day: d, at: places.get(d.slice(0, width)) + share(d), level: v.level }));
};

/** Litres become cubic metres where they would be large numbers */
export const scaled = (values, period) => (period === "year" || period === "total" ? { ...values, soft: values.soft / 1000, mixed: values.mixed / 1000 } : values);

/** null if no price is known */
export const costs = (values, prices) => {
    if (!prices || !(prices.water > 0 || prices.salt > 0)) return null;
    return (values.water / 1000) * prices.water + values.salt * prices.salt;
};

/** Holiday mode of the device: null | {active: true} | {from: time} */
export const holiday = (v, now = Date.now()) => {
    if (!(v > 0)) return null;
    return v === 1 || v * 1000 <= now ? { active: true } : { from: v * 1000 };
};

/** What the user should know, the most important first: [{kind, key, …}] */
export const alerts = (w, now = Date.now()) => {
    const list = [], h = holiday(w.holiday, now);
    if (w.online === false) list.push({ kind: "bad", key: "offline" });
    if (w.outOfService) list.push({ kind: "bad", key: "outOfService" });
    if (w.running) list.push({ kind: "bad", key: "running", hours: Math.max(1, Math.round((now - w.running.since) / 3600000)), litres: w.running.litres });
    if (w.problem > 0 && w.errors) list.push({ kind: "bad", key: "problem", codes: w.errors });
    if (w.saltLow) list.push({ kind: "salt", key: "saltLow", level: Math.round(w.saltLevel), days: Math.max(0, Math.round(w.saltDays)) });
    if (h) list.push(h.active ? { kind: "info", key: "holiday" } : { kind: "info", key: "holidayFrom", from: h.from });
    return list;
};

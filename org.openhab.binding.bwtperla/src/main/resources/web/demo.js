// Invented data for ?demo=1, no real measurements. ?demo=1&alerts=1 also shows all hints.
import { addDays, dayOf } from "./kit/periods.js";

const zone = Intl.DateTimeFormat().resolvedOptions().timeZone, today = () => dayOf(Date.now(), zone);
const PATTERN = [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 6, 14, 22, 18, 9, 5, 4, 3, 3, 4, 6, 11, 9, 6, 4, 3, 3, 4, 5, 6, 7, 9, 12, 16, 14, 11, 9, 8, 10, 12, 8, 5, 3, 1, 0, 0];
const noise = (n) => { const x = Math.sin(n * 12.9898) * 43758.5453; return x - Math.floor(x); };
const number = (date) => Math.round(Date.parse(`${date}T00:00:00Z`) / 86400000);

const day = (date) => {
    const n = number(date), away = n % 97 < 9, until = date === today() ? new Date().getHours() * 2 + (new Date().getMinutes() >= 30 ? 1 : 0) : 48;
    const water = PATTERN.map((p, i) => (i > until ? 0 : Math.round(away ? 0 : p * (0.35 + 1.5 * noise(n * 48 + i)) * (n % 7 > 4 ? 1.25 : 1))));
    const soft = water.map((v) => Math.round(v * 0.765 * 10) / 10), sum = (l) => l.reduce((a, b) => a + b, 0);
    const regenerations = away ? Number(n % 3 === 0) : Number(n % 4 !== 0);
    return { water, soft, values: { water: sum(water), soft: sum(soft), salt: regenerations * 330, regenerations } };
};
const about = () => ({ configured: true, time: Date.now(), timeZone: zone, prices: { water: 4.6, salt: 0.6, currency: "EUR" } });

export const demo = async (name, query) => {
    if (name === "day") return { ...about(), date: query.get("date"), ...(query.get("date") > today() ? {} : day(query.get("date"))) };
    if (name === "days") {
        const days = {};
        for (let d = addDays(today(), -500); d <= today(); d = addDays(d, 1)) days[d] = day(d).values;
        return { ...about(), today: today(), days, months: {}, reading: false };
    }
    const now = Date.now(), all = new URLSearchParams(location.search).get("alerts") === "1", values = day(today()).values;
    return {
        ...about(), online: true, updated: now, today: values, usual: 348, flow: Math.floor(now / 20000) % 4 === 3 ? 0 : 420, hardnessIn: 18, hardnessOut: 6, softShare: 0.765,
        saltLevel: all ? 9 : 64, saltDays: all ? 8 : 71, saltLow: all, saltThreshold: 20, lastRegeneration: now - 20 * 3600000, holiday: all ? Math.round(now / 1000) + 5 * 86400 : 0,
        errors: all ? "12" : "", problem: all ? 1 : 0, outOfService: false, ...(all ? { running: { since: now - 3 * 3600000, litres: 62 } } : {})
    };
};

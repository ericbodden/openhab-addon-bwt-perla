// Invented data for ?demo=1, no real measurements. ?demo=1&alerts=1 also shows all hints, &regenerating=1 a regeneration.
import { addDays, dayOf } from "./kit/periods.js";

const zone = Intl.DateTimeFormat().resolvedOptions().timeZone, today = () => dayOf(Date.now(), zone);
const loaded = Date.now(); // water is flowing at first
const noise = (n) => { const x = Math.sin(n * 12.9898) * 43758.5453; return x - Math.floor(x); };
const number = (date) => Math.round(Date.parse(`${date}T00:00:00Z`) / 86400000);

const day = (date) => {
    const n = number(date), away = n % 97 < 9, done = date === today() ? (new Date().getHours() + 1) / 24 : 1;
    const water = away ? 0 : Math.round(340 * (0.6 + 0.7 * noise(n)) * (n % 7 > 4 ? 1.25 : 1) * done), regenerations = away ? Number(n % 3 === 0) : Number(n % 4 !== 0);
    const since = (((n - number(today()) + 30) % 75) + 75) % 75; // filled up every 75 days
    return { water, soft: Math.round(water * 0.765), salt: regenerations * 330, regenerations, level: Math.round(100 - since * 1.2) };
};
const about = () => ({ configured: true, time: Date.now(), timeZone: zone });

export const demo = async (name, query) => {
    if (name === "days") {
        const days = {};
        for (let d = addDays(today(), -500); d <= today(); d = addDays(d, 1)) days[d] = day(d);
        return { ...about(), today: today(), days, months: {}, reading: false, saltThreshold: 20 };
    }
    const now = Date.now(), all = new URLSearchParams(location.search).get("alerts") === "1", values = day(today());
    return {
        ...about(), online: true, updated: now, today: values, usual: 348, flow: Math.floor((now - loaded) / 20000) % 4 === 3 ? 0 : 420, hardnessIn: 18, hardnessOut: 6, softShare: 0.765, softShareMeasured: true, regenerationDays: 1.4, regenerationCount: 1204,
        customerService: { last: now - 66 * 86400000, next: now + 116 * 86400000 }, technicianService: { last: now - 400 * 86400000, next: now + 330 * 86400000 },
        saltLevel: all ? 9 : 64, saltDays: all ? 8 : 71, saltLow: all, saltThreshold: 20, lastRegeneration: now - 20 * 3600000, resin: 0.55, resinLitres: 540, resinNight: 0.4, nextRegeneration: { time: Date.parse(`${addDays(today(), 1)}T02:00:00`), daytime: false }, ...(new URLSearchParams(location.search).get("regenerating") === "1" ? { flow: 0, resin: 0, regenerating: { since: loaded - 25 * 60000, until: loaded + 38 * 60000 } } : {}), holiday: all ? Math.round(now / 1000) + 5 * 86400 : 0,
        errors: all ? "12" : "", problem: all ? 1 : 0, outOfService: false, ...(all ? { running: { since: now - 3 * 3600000, litres: 62 } } : {})
    };
};

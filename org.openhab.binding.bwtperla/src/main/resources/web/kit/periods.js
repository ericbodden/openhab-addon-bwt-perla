// Calendar days "YYYY-MM-DD" and periods, without DOM or network.
export const PERIODS = ["day", "week", "month", "year", "total"];

const two = (n) => String(n).padStart(2, "0");
const utc = (date) => new Date(`${date}T00:00:00Z`);
const iso = (y, m, d) => new Date(Date.UTC(y, m, d)).toISOString().slice(0, 10);
const parts = (date) => date.split("-").map(Number);

/** Day of a moment in a time zone */
export const dayOf = (time, timeZone) => {
    const p = Object.fromEntries(new Intl.DateTimeFormat("en-US", { timeZone, year: "numeric", month: "2-digit", day: "2-digit" })
        .formatToParts(new Date(time)).map((x) => [x.type, x.value]));
    return `${p.year}-${p.month}-${p.day}`;
};
export const isDay = (text) => /^\d{4}-\d\d-\d\d$/.test(text || "") && !Number.isNaN(utc(text).getTime()) && utc(text).toISOString().startsWith(text);
export const addDays = (date, n) => { const [y, m, d] = parts(date); return iso(y, m - 1, d + n); };

/** First day of the period containing date, moved by n periods. weekStart: 1 = Monday to 7 = Sunday */
export const startOf = (period, date, n = 0, weekStart = 1) => {
    const [y, m] = parts(date);
    if (period === "week") return addDays(date, -((utc(date).getUTCDay() - weekStart + 7) % 7) + 7 * n);
    if (period === "month") return iso(y, m - 1 + n, 1);
    if (period === "year") return iso(y + n, 0, 1);
    if (period === "total") return "2000-01-01";
    return addDays(date, n);
};

/** Moves by n periods and keeps the day (the 31st becomes the last day of short months), never beyond today */
export const move = (period, date, n, today, weekStart = 1) => {
    let next = addDays(date, period === "week" ? 7 * n : n);
    if (period === "month" || period === "year") {
        const [y, m, d] = parts(date), month = m - 1 + (period === "month" ? n : 12 * n);
        next = iso(y, month, Math.min(d, new Date(Date.UTC(y, month + 1, 0)).getUTCDate()));
    }
    return startOf(period, next, 0, weekStart) >= startOf(period, today, 0, weekStart) ? today : next;
};

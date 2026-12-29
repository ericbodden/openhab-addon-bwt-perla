// Texts from i18n/<language>.json, numbers and dates by Intl.
export const LANGUAGES = ["en", "de"]; // the first one is the fallback
let texts = {}, fallback = {}, locale = "en";

/** First supported language of a list like ["fr-FR", "de-AT"], with its region: "de-AT" */
export const choose = (wanted) => wanted.find((l) => LANGUAGES.includes(String(l).slice(0, 2).toLowerCase())) || LANGUAGES[0];

export const setTexts = (l, own, english) => { locale = l; texts = own; fallback = english; };
export const load = async (wanted) => {
    const l = choose(wanted), get = async (n) => (await fetch(`i18n/${n}.json`)).json();
    const [own, english] = await Promise.all([get(l.slice(0, 2).toLowerCase()), get(LANGUAGES[0])]);
    setTexts(l, own, english);
};
export const language = () => locale;
export const t = (key, values = {}) => (texts[key] ?? fallback[key] ?? key).replace(/\{(\w+)\}/g, (_, k) => values[k] ?? "");

export const num = (v, digits = 1) => v.toLocaleString(locale, { minimumFractionDigits: digits, maximumFractionDigits: digits });
/** Calendar day "YYYY-MM-DD" */
export const formatDay = (date, options) => new Date(`${date}T12:00:00Z`).toLocaleDateString(locale, { ...options, timeZone: "UTC" });
export const formatDays = (from, to, options) =>
    new Intl.DateTimeFormat(locale, { ...options, timeZone: "UTC" }).formatRange(new Date(`${from}T12:00:00Z`), new Date(`${to}T12:00:00Z`));
export const formatTime = (time, timeZone) => new Date(time).toLocaleTimeString(locale, { hour: "2-digit", minute: "2-digit", timeZone });
/** First day of the week: 1 = Monday to 7 = Sunday */
export const weekStart = () => {
    try { const l = new Intl.Locale(locale); return (l.getWeekInfo?.() ?? l.weekInfo)?.firstDay ?? 1; } catch { return 1; }
};

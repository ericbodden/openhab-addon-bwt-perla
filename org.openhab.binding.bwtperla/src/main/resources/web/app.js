// Control. Parameters: ?demo=1, ?theme=light|dark, ?lang=de|en, ?view=live|history, ?period=day|week|month|year|total, ?date=YYYY-MM-DD,
// ?aspect=water|salt, ?device=<UID of the thing>
import * as D from "./data.js";
import { demo } from "./demo.js";
import { getJson } from "./kit/auth.js";
import { BarChart } from "./kit/barchart.js";
import { formatDay, formatDays, language, load as loadTexts, num, t, weekStart } from "./kit/i18n.js";
import * as P from "./kit/periods.js";
import { drawHouse, keyFigures, litres, sentence, showAlerts } from "./live.js";

const $ = (id) => document.getElementById(id);
const parameter = new URLSearchParams(location.search);
const isDemo = parameter.get("demo") === "1";
const get = (path) => {
    const [name, query] = path.split("?"), q = new URLSearchParams(query);
    if (isDemo) return demo(name, q);
    if (parameter.get("device")) q.set("device", parameter.get("device"));
    return getJson(`waterdashboard/${name}${q.size ? `?${q}` : ""}`);
};

await loadTexts(parameter.get("lang") ? [parameter.get("lang")] : [...(navigator.languages || [navigator.language])]);
document.documentElement.lang = language();
document.querySelectorAll("[data-text]").forEach((e) => { e.textContent = t(e.dataset.text); });
document.querySelectorAll("[data-label]").forEach((e) => { e.setAttribute("aria-label", t(e.dataset.label)); if (e.tagName === "BUTTON") e.title = t(e.dataset.label); });

const choice = (name, allowed, otherwise) => (allowed.includes(parameter.get(name)) ? parameter.get(name) : otherwise);
let zone = Intl.DateTimeFormat().resolvedOptions().timeZone; // replaced by the one of openHAB with the first answer
const today = () => P.dayOf(Date.now(), zone);
const firstDay = weekStart();
let view = choice("view", ["live", "history"], parameter.has("period") || parameter.has("date") ? "history" : "live");
let period = choice("period", P.PERIODS, "day");
let date = P.isDay(parameter.get("date")) ? parameter.get("date") : today();
let aspect = choice("aspect", ["water", "salt"], "water"), prices = null, request = 0, state = null, lastLive = null;
const startOf = (d, n = 0) => P.startOf(period, d, n, firstDay);
const shownAspect = () => (period === "day" ? "water" : aspect); // salt is used at the regeneration, half hours make no sense
const PARTS = { water: [{ field: "soft", color: "soft" }, { field: "mixed", color: "mixed" }], salt: [{ field: "salt", color: "salt" }] };
const parts = () => PARTS[shownAspect()];
const money = (v) => new Intl.NumberFormat(language(), { style: "currency", currency: prices.currency }).format(v);

const say = (text, link) => {
    const all = text || (isDemo ? t("demo") : "");
    $("message").hidden = !all;
    $("message").textContent = all;
    if (link) $("message").append(" ", Object.assign(document.createElement("a"), { href: link.href, target: "_top", textContent: t(link.text) }));
};
const failed = (error) => {
    $("footer").hidden = isDemo || error.status === 401 || error.status === 403;
    if (error.status === 401) say(t("login"), { href: "/", text: "loginLink" });
    else if (error.status === 403) say(t("forbidden"));
    else { console.error(error); say(t("failed", { error: error.message })); }
};
const learn = (answer) => {
    if (answer.timeZone && answer.timeZone !== zone) {
        const was = today();
        zone = answer.timeZone;
        if (date === was) date = today();
    }
    if (answer.prices) prices = answer.prices;
    if (answer.colors) window.applyColors(answer.colors);
    if (answer.configured === false) { $("live").hidden = $("history").hidden = true; say(t("noDevice"), { href: "/settings/things/add", text: "addDevice" }); return false; }
    return true;
};

// ---- tiles ----
const tile = (color, on, onClick) => {
    const b = document.createElement("button");
    b.type = "button";
    b.innerHTML = '<span class="name"><i></i><span class="text"></span><b class="switch"></b></span><span class="value"></span><span class="extra"></span>';
    b.setAttribute("aria-pressed", String(on));
    if (color) b.style.setProperty("--color", `var(--${color})`); else b.querySelector("i").remove();
    if (onClick) b.addEventListener("click", () => b.setAttribute("aria-pressed", String(onClick())));
    else { b.disabled = true; b.querySelector(".switch").remove(); b.setAttribute("aria-pressed", "true"); }
    $("legend").append(b);
    return (name, value, extra = "") => {
        b.querySelector(".text").textContent = name;
        b.querySelector(".value").textContent = value;
        b.querySelector(".extra").textContent = extra;
    };
};
let tiles = {};
const buildTiles = () => {
    $("legend").replaceChildren();
    tiles = { sum: tile(shownAspect() === "salt" ? "salt" : null, true) };
    if (shownAspect() === "water") parts().forEach((p) => { tiles[p.field] = tile(p.color, !chart.off.has(p.field), () => { chart.toggle(p.field); return !chart.off.has(p.field); }); });
    else { tiles.perCubic = tile(null, true); tiles.regenerations = tile(null, true); }
    tiles.last = tile(null, true);
};
const kg = (v) => `${num(v, v < 10 ? 2 : 1)} kg`;
const fillTiles = (v, whole) => {
    if (!v.days && v.slot === undefined) { // nothing is known, which is not the same as nothing used
        const names = shownAspect() === "water" ? { sum: "waterTotal", soft: "softened", mixed: "mixedIn", last: "salt" } : { sum: "saltTotal", perCubic: "perCubic", regenerations: "regenerations", last: "waterTotal" };
        Object.entries(names).forEach(([k, name]) => tiles[k](t(name), "–"));
        return;
    }
    const percent = (x) => (v.water > 0 ? `${num((x / v.water) * 100, 0)} %` : ""), cost = D.costs(v, prices);
    const perDay = whole && v.days > 1 ? t("perDay", { v: litres(v.water / v.days) }) : "", salt = v.partial && !v.salt ? "–" : `${v.partial ? "≥ " : ""}${kg(v.salt)}`;
    if (shownAspect() === "water") {
        tiles.sum(t("waterTotal"), litres(v.water, v.estimated), perDay);
        const split = !v.whole;
        tiles.soft(t("softened"), split ? litres(v.soft, v.estimated) : "–", split ? percent(v.soft) : "");
        tiles.mixed(t("mixedIn"), split ? litres(v.mixed, v.estimated) : "–", split ? percent(v.mixed) : "");
        if (cost === null || (v.slot !== undefined)) tiles.last(t("salt"), v.slot === undefined ? salt : "–"); else tiles.last(t("costs"), `${v.partial ? "≥ " : ""}${money(cost)}`, t("saltIncluded", { v: salt }));
    } else {
        tiles.sum(t("saltTotal"), salt);
        tiles.perCubic(t("perCubic"), v.saltWater > 100 ? kg(v.salt / (v.saltWater / 1000)) : "–", t("ofWater"));
        tiles.regenerations(t("regenerations"), v.partial && !v.salt ? "–" : num(v.regenerations, 0), whole && v.regenerations >= 1 && v.days > 1 && !v.partial ? t("everyDays", { v: num(v.days / v.regenerations, 1) }) : "");
        if (prices?.salt > 0) tiles.last(t("saltCosts"), money(v.salt * prices.salt)); else tiles.last(t("waterTotal"), litres(v.water, v.estimated));
    }
};

// ---- history ----
const remark = (v) => [v.estimated ? t("estimated") : "", v.partial && shownAspect() === "salt" ? t("incomplete") : ""].filter(Boolean).join(" · ");
const showBar = (i) => {
    if (!state || !tiles.sum) return;
    const e = i === null ? null : state.list[i], v = e ? { ...e.values, slot: e.slot } : state.sum;
    $("reading").classList.toggle("active", !!e);
    const hint = period === "total" && state.first ? t("since", { date: formatDay(state.first, { dateStyle: "medium" }) }) : t("tapBar");
    $("reading").textContent = [e ? e.long : state.list.length ? hint : "", remark(v)].filter(Boolean).join(" · ");
    $("open").hidden = !e || !e.target || e.target.date > today();
    fillTiles(v, !e || period === "year" || period === "total");
};
const chart = new BarChart($("bars"), showBar);

const heading = () => {
    const from = startOf(date), now = startOf(today()), f = formatDay;
    const isNow = from === now, isPrevious = from === startOf(now, -1), to = P.addDays(startOf(date, 1), -1);
    const [title, under] = {
        day: () => [isNow ? t("today") : isPrevious ? t("yesterday") : f(from, { weekday: "long" }), f(from, { day: "numeric", month: "long", year: "numeric" })],
        week: () => [t(isNow ? "thisWeek" : isPrevious ? "lastWeek" : "week"), formatDays(from, to, { day: "numeric", month: "short", year: "numeric" })],
        month: () => [f(from, { month: "long" }), from.slice(0, 4)],
        year: () => [from.slice(0, 4), t(isNow ? "yearSoFar" : "wholeYear")],
        total: () => [t("total"), t("allYears")]
    }[period]();
    $("title").textContent = title;
    $("date").textContent = under;
    $("next").disabled = $("current").disabled = from >= now;
    $("next").parentElement.hidden = period === "total";
};
const label = (e) => {
    if (e.slot !== undefined) {
        const clock = (s) => `${Math.floor(s / 2)}:${s % 2 ? "30" : "00"}`;
        return { ...e, label: String(e.slot / 2), tick: e.slot % 6 === 0, long: t("between", { from: clock(e.slot), to: clock(e.slot + 1) }) };
    }
    const [short, long] = {
        week: [{ weekday: "short" }, { weekday: "short", day: "numeric", month: "long" }],
        month: [{ day: "numeric" }, { weekday: "short", day: "numeric", month: "long" }],
        year: [{ month: "narrow" }, { month: "long", year: "numeric" }],
        total: [{ year: "numeric" }, { year: "numeric" }]
    }[period];
    return { ...e, label: period === "month" ? String(Number(e.day.slice(8))) : formatDay(e.day, short), long: formatDay(e.day, long) };
};
const loadHistory = async (silent) => {
    const id = ++request, isDay = period === "day";
    if (!silent) {
        heading();
        $("aspects").hidden = isDay;
        $("open").hidden = true;
        $("bars").classList.add("loading"); // old content must not stay below a new title
        state = null;
        buildTiles();
        $("reading").textContent = "";
    }
    try {
        const shown = date, answer = await get(isDay ? `day?date=${shown}` : "days");
        if (id !== request || !learn(answer)) return;
        if (date !== shown) { loadHistory(false); return; } // it is another day in the time zone of openHAB
        let list, first = null, sum;
        if (isDay) {
            list = D.slots(answer) || [];
            sum = D.sum([D.read(answer.values)]);
        } else {
            ({ list, first } = D.bars(period, date, answer, today(), firstDay));
            sum = D.sum(list.map((e) => (e.values.days ? { ...e.values, salt: e.values.partial && !e.values.salt ? null : e.values.salt } : null)));
            sum.partial ||= list.some((e) => e.values.partial);
            sum.saltWater = list.reduce((s, e) => s + e.values.saltWater, 0);
        }
        list = list.map(label);
        state = { list, first, sum };
        const inCubic = period === "year" || period === "total", salty = shownAspect() === "salt";
        chart.set(list.map((e) => ({ ...e, values: D.scaled(e.values, period) })), parts(), !silent, t(salty ? "saltIn" : inCubic ? "waterInCubic" : "waterIn"), salty ? 0.1 : inCubic ? 0.1 : 5);
        if (answer.history === false) say(t("noHistory"), { href: `/settings/things/${answer.device}`, text: "openDevice" });
        else if (isDay && !answer.values) say(t("noDay"));
        else if (isDay && !answer.water) say(t("noCurve"));
        else if (!isDay && !sum.days) say(t("noPeriod"));
        else say(answer.reading ? t("importing") : "");
        $("bars").classList.remove("loading");
    } catch (error) { if (id === request) failed(error); }
};

// ---- now ----
const showLive = () => { if (lastLive) { drawHouse($("house"), lastLive); $("sentence").textContent = sentence(lastLive); } };
const loadLive = async () => {
    try {
        const w = await get("live");
        if (view !== "live" || !learn(w)) return;
        lastLive = w;
        $("live").hidden = false;
        showLive();
        showAlerts($("alerts"), w, zone);
        const values = D.read(w.today);
        keyFigures($("figures"), w, zone, values && prices.water > 0 ? (values.water / 1000) * prices.water : null, money);
        say("");
    } catch (error) { if (view === "live") failed(error); }
};
new ResizeObserver(showLive).observe($("house"));

// ---- controls ----
// In openHAB the page runs without its header, so it needs its own way back
if (window.parent !== window) {
    $("close").hidden = false;
    $("close").addEventListener("click", () => {
        if (window.parent.history.length > 1) window.parent.history.back(); else window.parent.location.href = "/";
    });
}
$("footer").hidden = isDemo;
const tabs = (id, value) => $(id).querySelectorAll("[data-value]").forEach((b) => b.setAttribute("aria-selected", String(b.dataset.value === value)));
const change = () => {
    tabs("views", view);
    tabs("periods", period);
    $("aspects").querySelectorAll("button").forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.value === aspect)));
    $("live").hidden = view !== "live" || !lastLive;
    $("history").hidden = view !== "history";
    if (view === "live") { request++; loadLive(); } else loadHistory(false);
};
const onChoice = (id, set) => $(id).addEventListener("click", (e) => { const b = e.target.closest("[data-value]"); if (b) { set(b.dataset.value); change(); } });
onChoice("views", (v) => { view = v; });
onChoice("periods", (v) => { period = v; });
onChoice("aspects", (v) => { aspect = v; chart.off.clear(); });
$("open").addEventListener("click", () => { const target = state.list[chart.selected].target; period = target.period; date = target.date; change(); });

const browse = (n) => {
    if (period === "total" || (n > 0 && $("next").disabled)) return;
    date = P.move(period, date, n, today(), firstDay);
    loadHistory(false);
};
$("previous").addEventListener("click", () => browse(-1));
$("next").addEventListener("click", () => browse(1));
$("current").addEventListener("click", () => { date = today(); loadHistory(false); });
["head", "bars"].forEach((id) => { // swiping browses
    let start = null;
    $(id).addEventListener("pointerdown", (e) => { start = e.pointerType === "mouse" ? null : [e.clientX, e.clientY]; });
    $(id).addEventListener("pointerup", (e) => {
        if (!start) return;
        const dx = e.clientX - start[0], dy = e.clientY - start[1];
        start = null;
        if (Math.abs(dx) > 50 && Math.abs(dx) > 2 * Math.abs(dy)) browse(dx > 0 ? -1 : 1);
    });
});
let shownToday = today();
const tick = () => {
    if (document.hidden || view !== "history") return;
    if (today() !== shownToday) { // midnight: follow if the old current day was shown
        const followed = date === shownToday;
        shownToday = today();
        if (followed) date = shownToday;
        loadHistory(false);
    } else if (startOf(date) === startOf(today())) loadHistory(true);
};
setInterval(() => { if (!document.hidden && view === "live") loadLive(); }, 5000);
setInterval(tick, 60000);
document.addEventListener("visibilitychange", () => { if (!document.hidden) { if (view === "live") loadLive(); else tick(); } });
change();

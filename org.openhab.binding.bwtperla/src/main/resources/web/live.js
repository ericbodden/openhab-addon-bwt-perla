// View "Now": a drawn section through a house. Water comes in from the street; one part runs through the resin, one part past it.
import { alerts } from "./data.js";
import { formatDay, language, num, t } from "./kit/i18n.js";
import { dayOf } from "./kit/periods.js";

const LINES = {
    in: { d: "M0,262H112", color: "mixed", length: 112 },
    soft: { d: "M112,262H182", color: "soft", length: 70 },
    mixed: { d: "M112,262V192Q112,184 120,184H174Q182,184 182,192V262", color: "mixed", length: 220 },
    out: { d: "M182,262H268Q276,262 276,254V126Q276,118 268,118H249Q243,118 243,124", color: "soft", length: 257 }
};
const BRINE = "M202,234H164", BEADS = 22;
const beads = Array.from({ length: BEADS }, (_, i) => `<circle cx="${136 + (i % 4) * 7.5 + (Math.floor(i / 4) % 2) * 2}" cy="${214 + Math.floor(i / 4) * 8.5}" r="2.6"/>`).join("");
const house = () => `<svg viewBox="0 0 360 290" aria-hidden="true">
<path class="earth" d="M0,172H360V290H0Z"/>
<path class="wall" d="M84,104L192,30L300,104V282H84Z"/>
<path class="room" d="M92,108L192,40L292,108V168H92Z"/><path class="room" d="M92,176H292V274H92Z"/>
<path class="roof" d="M70,114L192,30L314,114"/>
<path class="floor" d="M0,172H84M300,172H360"/>
${Object.values(LINES).map((l) => `<path class="line" d="${l.d}"/>`).join("")}
${Object.entries(LINES).map(([n, l]) => `<path class="line inner" id="way-${n}" d="${l.d}"/>`).join("")}
<path class="brine" d="${BRINE}"/><rect class="resin" x="130" y="202" width="34" height="66" rx="9"/><g class="beads">${beads}</g>
<g class="pulses">${Object.keys(LINES).map((n) => `<g data-p="${n}"></g>`).join("")}<g data-p="brine"></g></g>
<rect class="store" x="202" y="206" width="38" height="46" rx="5"/><rect class="level" x="205" width="32" rx="2.5"/><path class="mark"/>
<path class="stream" d="M243,128V144"/>
<path class="basin" d="M218,146H266Q264,166 250,166H234Q220,166 218,146Z"/>
<text class="n" x="104" y="118" data-w="label"></text><text class="w big" x="104" y="145" data-w="flow"></text><text class="k" x="104" y="162">${t("litresPerHour")}</text>
<text class="n" x="4" y="214">${t("supply")}</text><text class="w" x="4" y="240" data-w="in"></text>
<text class="n" x="306" y="214" data-w="tap"></text><text class="w" x="306" y="240" data-w="out"></text>
<text class="k" x="221" y="198" text-anchor="middle" data-w="salt"></text></svg>`;

/** Pulses of a line: more water = more and faster pulses. With a new speed go on where the first pulse is right now. */
export const pulse = (length, litres, color, time = 0, old = null) => {
    if (!(litres > 0)) return { html: "" };
    const p = litres / 250, speed = 17 + 30 * Math.min(1, Math.sqrt(p / 5)), duration = Number((length / speed).toFixed(2));
    const count = Math.max(1, Math.round((length / 75) * (1 + Math.min(2, p / 2))));
    const phase = old?.duration ? (((time - old.start) / old.duration) % 1 + 1) % 1 : 0, start = time - phase * duration;
    const html = (d) => Array.from({ length: count }, (_, i) => `<g fill="var(--${color})"><circle r="6.5" opacity=".28"/><circle r="3.2"/><animateMotion dur="${duration}s" begin="${(start - (i * duration) / count).toFixed(2)}s" repeatCount="indefinite" path="${d}"/></g>`).join("");
    return { html, start, duration };
};

const fit = (text, room) => {
    text.style.fontSize = "";
    const width = text.getComputedTextLength(), size = parseFloat(getComputedStyle(text).fontSize);
    if (width > room) text.style.fontSize = `${((size * room) / width).toFixed(1)}px`;
};
const known = (v) => Number.isFinite(v);
/** Part of the resin that is free again, judged by the time only */
export const regenerated = (r, now = Date.now()) => (r.since ? Math.min(0.99, Math.max(0, (now - r.since) / (r.until - r.since))) : 0.5);
/** Rough, but neither full nor empty as long as it is not */
export const usedBeads = (left) => (!known(left) || left >= 1 ? 0 : left <= 0 ? BEADS : Math.min(BEADS - 1, Math.max(1, Math.round((1 - left) * BEADS))));

export const drawHouse = (el, w) => {
    if (!el.querySelector("svg")) el.innerHTML = house();
    const f = (s) => el.querySelector(s), calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
    const flow = w.online === false ? 0 : w.flow || 0, share = known(w.softShare) ? w.softShare : 1;
    const set = (name, text, room) => { const n = f(`[data-w="${name}"]`); n.textContent = text; fit(n, room); };
    set("label", t("flowNow"), 104);
    set("tap", t("atTap"), 52);
    set("flow", known(w.flow) && w.online !== false ? num(flow, 0) : "–", 104);
    set("in", known(w.hardnessIn) ? `${num(w.hardnessIn, 0)} °dH` : "–", 74);
    set("out", known(w.hardnessOut) ? `${num(w.hardnessOut, 0)} °dH` : "–", 52);
    set("salt", known(w.saltLevel) ? t("saltAt", { v: num(w.saltLevel, 0) }) : "", 74);
    const h = 40 * Math.min(1, Math.max(0, (w.saltLevel || 0) / 100));
    f(".level").setAttribute("height", h.toFixed(1));
    f(".level").setAttribute("y", (249 - h).toFixed(1));
    const mark = (249 - 0.4 * (w.saltThreshold || 0)).toFixed(1); // same scale as the level
    f(".mark").setAttribute("d", w.saltThreshold > 0 ? `M204,${mark}H238` : "");
    f(".mark").classList.toggle("over", w.saltLevel > w.saltThreshold);
    // the water comes from above, so there the resin is used up first; while it regenerates it becomes free again
    const busy = !!w.regenerating && w.online !== false, resin = busy ? regenerated(w.regenerating) : w.resin;
    f("svg").classList.toggle("regenerating", busy);
    f(".beads").classList.toggle("known", known(resin));
    f(".beads").querySelectorAll("circle").forEach((c, i) => c.classList.toggle("used", i < usedBeads(resin)));
    f("svg").classList.toggle("flowing", flow > 0);
    const amounts = { in: flow, soft: flow * share, mixed: flow * (1 - share), out: flow };
    const state = (el.pulses ||= {}), time = f("svg").getCurrentTime();
    Object.entries(LINES).forEach(([n, l]) => {
        const litres = Math.round(amounts[n] / 10) * 10, active = amounts[n] > 0;
        f(`#way-${n}`).style.stroke = active ? `var(--${l.color})` : "";
        const shown = calm ? 0 : active ? Math.max(10, litres) : 0;
        if (state[n]?.litres === shown) return;
        state[n] = { ...pulse(l.length, shown, l.color, time, state[n]), litres: shown };
        f(`[data-p="${n}"]`).innerHTML = shown ? state[n].html(l.d) : "";
    });
    if (state.brine !== (busy && !calm)) {
        state.brine = busy && !calm;
        f('[data-p="brine"]').innerHTML = state.brine ? pulse(38, 250, "salt", time).html(BRINE) : "";
    }
    el.setAttribute("aria-label", sentence(w));
};

export const sentence = (w) => (w.online === false ? t("noAnswer") : w.flow > 0 ? t("flowing", { v: num(w.flow, 0) }) : w.regenerating ? t("regenerating") : t("notFlowing"));

export const litres = (v, estimated) => (!known(v) ? "–" : `${estimated ? "≈ " : ""}${v < 1000 ? `${num(v, 0)} l` : `${num(v / 1000, v < 10000 ? 2 : 1)} m³`}`);

export const showAlerts = (el, w, zone) => {
    el.replaceChildren(...alerts(w).map((a) => {
        const card = document.createElement("div"), title = document.createElement("b"), text = document.createElement("span");
        card.className = "alert";
        card.dataset.kind = a.kind;
        const when = a.from ? new Date(a.from).toLocaleDateString(document.documentElement.lang, { day: "numeric", month: "long", timeZone: zone }) : "";
        title.textContent = t(`alert.${a.key}`, { ...a, from: when });
        text.textContent = t(`alert.${a.key}.text`, { ...a, from: when, litres: litres(a.litres ?? 0) });
        card.append(title, " ", text);
        return card;
    }));
};

/** Like "2 days ago" */
export const ago = (time, now = Date.now()) => {
    const minutes = Math.max(1, Math.round((now - time) / 60000)), hours = Math.round(minutes / 60), days = Math.round(minutes / 1440);
    const [value, unit] = minutes < 60 ? [minutes, "minute"] : hours < 36 ? [hours, "hour"] : [days, "day"];
    return new Intl.RelativeTimeFormat(language(), { numeric: "always" }).format(-value, unit);
};

/** Calendar days from now to a time, as "in 116 days", "today" or how long it is overdue */
export const until = (time, zone, now = Date.now()) => {
    const days = Math.round((Date.parse(dayOf(time, zone)) - Date.parse(dayOf(now, zone))) / 86400000);
    return days < 0 ? t("overdue", { v: num(-days, 0) }) : new Intl.RelativeTimeFormat(language(), { numeric: "auto" }).format(days, "day");
};

/** Like "tomorrow, about 3:00". In the daytime it depends too much on the use for telling the hour. */
export const expected = (next, zone, now = Date.now()) => {
    const day = until(Math.max(next.time, now), zone, now);
    if (next.daytime) return day;
    const hour = new Date(Math.round(next.time / 1800000) * 1800000).toLocaleTimeString(language(), { hour: "numeric", minute: "2-digit", timeZone: zone });
    return t("dayAbout", { day, time: hour });
};

export const keyFigures = (el, w, zone) => {
    const row = (color, name, value, share, small, mark) => `<div class="figure" style="--color:var(--${color})"><p><span>${name}</span><b>${value}</b></p><div><i style="width:${Math.min(100, Math.max(0, share || 0)).toFixed(1)}%"></i>${mark > 0 ? `<u${share > mark ? ' class="over"' : ""} style="left:${Math.min(100, mark)}%"></u>` : ""}</div><small>${small}</small></div>`;
    const day = (time) => formatDay(dayOf(time, zone), { dateStyle: "medium" });
    const service = (name, s) => (s ? `<p><span>${name}</span><b${s.next < Date.now() ? ' class="bad"' : ""}>${until(s.next, zone)}</b></p><small>${day(s.next)} · ${t("lastTime", { date: day(s.last) })}</small>` : "");
    const services = [service(t("serviceOwn"), w.customerService), service(t("serviceTechnician"), w.technicianService)].filter(Boolean);
    const today = w.today, used = today?.water ?? null;
    const about = [w.usual ? t("usual", { v: litres(w.usual) }) : "", w.softShareMeasured ? t("softPart", { v: num(Math.round(100 * w.softShare), 0) }) : ""].filter(Boolean).join(" · ");
    const left = known(w.resin) ? t("resinLeft", { v: num(w.resin * 100, 0) }) + (known(w.resinLitres) ? t("enoughFor", { v: litres(Math.round(w.resinLitres / 10) * 10) }) : "") : "";
    const busy = w.regenerating, minutes = busy?.until ? Math.round((busy.until - Date.now()) / 60000) : 0;
    const when = w.nextRegeneration ? expected(w.nextRegeneration, zone) : "";
    const upcoming = busy ? row("salt", t("regenerationNow"), t("running"), busy.since ? regenerated(busy) * 100 : 0, minutes > 0 ? t("minutesLeft", { v: num(minutes, 0) }) : t("soonDone"))
        : known(w.resin) ? row("soft", t("nextRegeneration"), when, w.resin * 100, left, w.resinNight * 100)
        : `<div class="figure plain"><p><span>${t("nextRegeneration")}</span><b>${when}</b></p><small>${t("resinLater")}</small></div>`;
    el.innerHTML = row("soft", t("waterToday"), litres(used, today?.estimated), w.usual && used !== null ? (used / w.usual) * 100 : 0, about || t("usualLater"))
        + (known(w.saltLevel) ? row("salt", t("saltStock"), `${num(w.saltLevel, 0)} %`, w.saltLevel, [w.saltDays >= 0 ? t("saltLasts", { v: num(w.saltDays, 0) }) : "", w.saltThreshold > 0 ? t("warnsFrom", { v: num(w.saltThreshold, 0) }) : ""].filter(Boolean).join(" · "), w.saltThreshold) : "")
        + (busy || w.nextRegeneration ? upcoming : "")
        + `<div class="figure plain" id="last"><p><span>${t("regeneration")}</span><b>${w.lastRegeneration ? ago(w.lastRegeneration) : "–"}</b></p><small>${[known(w.regenerationDays) ? t("lately", { v: num(w.regenerationDays, 1) }) : "", w.regenerationCount > 0 ? t("altogether", { v: num(w.regenerationCount, 0) }) : ""].filter(Boolean).join(" · ")}</small></div>`
        + (services.length ? `<div class="figure plain" id="services">${services.join("")}</div>` : "");
};

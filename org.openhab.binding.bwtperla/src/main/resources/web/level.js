// Salt level below the bars, as a line because it belongs to moments and not to periods. The places on the horizontal axis are those of the bars.
import { num, t } from "./kit/i18n.js";

const DAY = 86400000, TOP = 24, HEIGHT = 86;

export const drawLevel = (el, points, { left, count, threshold, selected }) => {
    const width = el.clientWidth;
    if (!width || !points.length) return;
    const end = width - 12, field = (end - left) / count, x = (at) => (left + at * field).toFixed(1), y = (v) => (TOP + HEIGHT * (1 - Math.min(100, Math.max(0, v)) / 100)).toFixed(1);
    const parts = []; // a new line after days without values
    points.forEach((p, i) => { if (i && Date.parse(p.day) - Date.parse(points[i - 1].day) <= 4 * DAY) parts.at(-1).push(p); else parts.push([p]); });
    const line = (l) => l.map((p, i) => `${i ? "L" : "M"}${x(p.at)},${y(p.level)}`).join("");
    el.innerHTML = `<svg viewBox="0 0 ${width} ${TOP + HEIGHT + 8}" height="${TOP + HEIGHT + 8}" aria-hidden="true"><text class="title" x="16" y="14">${t("levelIn")}</text>`
        + (selected === null ? "" : `<rect x="${x(selected)}" y="${TOP - 4}" width="${field}" height="${HEIGHT + 4}" fill="var(--lines)" rx="4"/>`)
        + [0, 50, 100].map((v) => `<line x1="${left}" x2="${end}" y1="${y(v)}" y2="${y(v)}" stroke="var(--${v ? "lines" : "zero"})"/><text x="${left - 7}" y="${Number(y(v)) + 4}" text-anchor="end">${num(v, 0)}</text>`).join("")
        + parts.map((l) => (l.length > 1 ? `<path class="area" d="${line(l)}L${x(l.at(-1).at)},${y(0)}L${x(l[0].at)},${y(0)}Z"/><path class="line" d="${line(l)}"/>` : `<circle cx="${x(l[0].at)}" cy="${y(l[0].level)}" r="3" fill="var(--salt)"/>`)).join("")
        + (threshold > 0 ? `<line class="limit" x1="${left}" x2="${end}" y1="${y(threshold)}" y2="${y(threshold)}"/>` : "") + "</svg>";
};

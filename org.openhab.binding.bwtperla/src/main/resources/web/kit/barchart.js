// Stacked bars as SVG. An entry: {label, values, total?, tick?}; tick says whether to show the label, else as many as fit.
import { num } from "./i18n.js";

const layout = () => globalThis.document?.documentElement.dataset.layout; // see theme.js
/** Height for a chart: fixed in portrait, what is left of the window on a tablet in landscape. below: everything under the chart */
export const heightFor = (el, normal, frame, below = 84) => {
    if (layout() !== "wide") return normal;
    const top = el.getBoundingClientRect().top + scrollY;
    return Math.round(Math.min(620, Math.max(150, innerHeight - top - frame - below)));
};
/** In the flat arrangement the page gives the height, and it may change alone, for example with a message */
const resized = (chart) => chart.el.clientWidth !== chart.width || (layout() === "flat" && chart.el.clientHeight !== chart.room);

/** Round grid values (always with zero); the axis ends just behind the data to waste no space. */
export const axis = (min, max, target = 5) => {
    const range = Math.max(max - min, 0.05);
    const raw = range / target;
    const p = 10 ** Math.floor(Math.log10(raw));
    const step = [1, 2, 5, 10].map((f) => f * p).find((s) => s >= raw * 0.75);
    const margin = range * 0.04, u = min < 0 ? min - margin : 0, o = max + margin;
    const values = [];
    for (let i = Math.ceil(u / step - 1e-9); i * step <= o; i++) values.push(i * step + 0); // + 0 turns -0 into 0
    return { min: u, max: o, step, values };
};

/** Decimals that tell the grid values apart */
export const digits = (step) => Math.max(0, -Math.floor(Math.log10(step) + 1e-9));

/** Stacked bars for week, month, year and total. normal: height in portrait; extra: space needed below it on a tablet */
export class BarChart {
    constructor(el, onSelect) {
        Object.assign(this, { el, onSelect, list: null, selected: null, opacity: {}, off: new Set() });
        new ResizeObserver(() => { if (this.list && resized(this)) this.animate(true); }).observe(el);
        addEventListener("resize", () => { if (this.list && el.clientWidth) this.animate(true); });
        el.addEventListener("click", (e) => {
            if (!this.list) return;
            const i = Math.floor((e.clientX - el.getBoundingClientRect().left - this.left) / this.field);
            this.select(i >= 0 && i < this.list.length && i !== this.selected ? i : null);
        });
        el.addEventListener("keydown", (e) => {
            const s = { ArrowLeft: -1, ArrowRight: 1 }[e.key];
            if (e.key === "Escape") this.select(null);
            if (!s || !this.list) return;
            e.preventDefault();
            this.select(Math.min(this.list.length - 1, Math.max(0, this.selected === null ? (s > 0 ? 0 : this.list.length - 1) : this.selected + s)));
        });
    }

    /** parts: [{field, color}] from bottom to top; title: with the unit; least: smallest height of the axis */
    set(list, parts, fresh, title, least = 1) {
        const same = !fresh && this.list && this.list.length === list.length;
        Object.assign(this, { list, parts, title, least });
        if (!same) { this.selected = null; this.heights = null; }
        this.animate();
        this.onSelect(this.selected);
    }

    toggle(field) {
        if (!this.off.delete(field)) this.off.add(field);
        this.animate();
    }

    select(i) { this.selected = i; if (this.width) this.draw(); this.onSelect(i); }

    animate(atOnce = false) {
        cancelAnimationFrame(this.frame);
        this.width = this.el.clientWidth;
        if (!this.width || !this.list) return;
        const target = this.list.map((s) => this.parts.map((t) => (this.off.has(t.field) ? 0 : Math.max(0, s.values[t.field]))));
        const start = this.heights || target.map((z) => z.map(() => 0));
        const max = Math.max(this.least, ...target.map((z) => z.reduce((a, b) => a + b, 0)));
        const startMax = this.heights ? this.max : max, t0 = performance.now();
        const duration = atOnce || matchMedia("(prefers-reduced-motion: reduce)").matches ? 0 : 320;
        this.axisNow = axis(0, max);
        const step = (t) => {
            const a = duration ? Math.min(1, Math.max(0, (t - t0) / duration)) : 1, k = 1 - (1 - a) ** 3;
            this.max = startMax + (max - startMax) * k;
            this.heights = target.map((z, i) => z.map((v, j) => (start[i][j] || 0) + (v - (start[i][j] || 0)) * k));
            this.draw();
            if (a < 1) this.frame = requestAnimationFrame(step);
        };
        step(t0);
    }

    draw() {
        const flat = layout() === "flat", b = this.width, top = flat ? 24 : 34, below = flat ? 20 : 28;
        this.room = this.el.clientHeight;
        const height = flat ? Math.max(60, this.room - top - below) : heightFor(this.el, this.normal ?? 290, 62, 84 + (this.extra ?? 0));
        const bottom = top + height, h = bottom + below, end = b - 12, labelsAt = bottom + (flat ? 15 : 20);
        const peak = Math.max(...this.axisNow.values);
        this.left = peak >= 10000 ? 62 : peak >= 1000 ? 50 : 38;
        this.field = (end - this.left) / this.list.length;
        const thickness = Math.min(44, Math.max(3, this.field * 0.68)), y = (v) => bottom - (v / (this.max * 1.04)) * height;
        let s = `<svg viewBox="0 0 ${b} ${h}" height="${h}" aria-hidden="true"><text class="title" x="16" y="${flat ? 12 : 18}">${this.title}</text>`;
        this.axisNow.values.forEach((v) => {
            const yy = y(v);
            if (yy < top - 1) return;
            s += `<line x1="${this.left}" x2="${end}" y1="${yy}" y2="${yy}" stroke="var(--${v === 0 ? "zero" : "lines"})"/><text x="${this.left - 7}" y="${yy + 4}" text-anchor="end">${num(v, digits(this.axisNow.step))}</text>`;
        });
        const room = Math.max(...this.list.map((e) => e.label.length)) * 7.5 + 10;
        const every = [1, 2, 5, 10].find((n) => n * this.field >= room) || 10;
        this.list.forEach((e, i) => {
            const center = this.left + (i + 0.5) * this.field, x = center - thickness / 2, chosen = i === this.selected;
            if (e.total && i > 0) s += `<line x1="${center - this.field / 2}" x2="${center - this.field / 2}" y1="${top}" y2="${labelsAt + 4}" stroke="var(--zero)" stroke-dasharray="2 4"/>`;
            if (chosen) s += `<rect x="${center - this.field / 2}" y="${top - 4}" width="${this.field}" height="${height + 4}" fill="var(--lines)" rx="4"/>`;
            if (e.tick ?? (every === 1 || i === 0 || (i + 1) % every === 0)) s += `<text x="${center}" y="${labelsAt}" text-anchor="middle"${chosen ? ' class="title"' : ""}>${e.label}</text>`;
            const visible = this.heights[i].map((v, j) => [v, j]).filter(([v]) => (v / this.max) * height > 0.4);
            let base = 0;
            s += `<g opacity="${this.selected === null || chosen ? 1 : 0.5}">`;
            visible.forEach(([v, j], index) => {
                const o = y(base + v), u = y(base) - (index > 0 ? 1.5 : 0), hh = Math.max(0.5, u - o);
                const r = index === visible.length - 1 ? Math.min(4, thickness / 2, hh) : 0;
                s += `<path d="M${x},${u}V${o + r}q0,${-r} ${r},${-r}h${thickness - 2 * r}q${r},0 ${r},${r}V${u}Z" fill="var(--${this.parts[j].color})"/>`;
                base += v;
            });
            s += "</g>";
        });
        this.el.innerHTML = `${s}</svg>`;
    }
}

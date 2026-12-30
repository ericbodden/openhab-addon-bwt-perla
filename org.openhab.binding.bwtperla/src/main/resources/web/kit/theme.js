// Before the first paint: the arrangement (see below) and light or dark by ?theme=light|dark, else the choice in the main UI, else that of the openHAB app,
// else the system setting.
// Then the colours from the settings of the add-on, remembered from the last visit. The script element tells their names (data-colors) and
// the name to remember them by (data-name).
(() => {
    const { name = "dashboard", colors: names = "" } = document.currentScript?.dataset ?? {}, allowed = names.split(" ").filter(Boolean);
    const read = () => {
        const wanted = new URLSearchParams(location.search).get("theme");
        if (["light", "dark"].includes(wanted)) return wanted;
        try {
            const chosen = localStorage.getItem("openhab.ui:theme.dark");
            if (["light", "dark"].includes(chosen)) return chosen;
            if (parent !== window) return parent.document.documentElement.classList.contains("dark") ? "dark" : "light";
        } catch { /* embedded in a page of another address */ }
        try { // the Android app has a setting of its own, which the main UI follows, too
            const app = window.OHApp?.preferDarkMode?.();
            if (["light", "dark"].includes(app)) return app;
        } catch { /* not the app */ }
        return null;
    };
    const apply = () => {
        const theme = read();
        if (theme) document.documentElement.dataset.theme = theme; else delete document.documentElement.dataset.theme;
    };
    const rules = (colors) => Object.entries(colors || {}).filter(([k, v]) => allowed.includes(k) && /^#[0-9a-f]{6}$/i.test(v))
        .map(([k, v]) => `--${k}:${v};`).join("");
    window.applyColors = (colors) => {
        const light = rules(colors.light), dark = rules(colors.dark);
        let style = document.getElementById("colors");
        if (!style) {
            style = document.createElement("style");
            style.id = "colors";
            document.head.append(style);
        }
        const css = `:root{${light}}@media(prefers-color-scheme:dark){:root:not([data-theme="light"]){${dark}}}:root[data-theme="dark"]{${dark}}`;
        if (style.textContent !== css) style.textContent = css;
        try { localStorage.setItem(`${name}:colors`, JSON.stringify(colors)); } catch { /* only not remembered */ }
    };
    try {
        const known = JSON.parse(localStorage.getItem(`${name}:colors`));
        if (known) window.applyColors(known);
    } catch { /* none yet */ }
    apply();
    addEventListener("storage", apply);
    try {
        if (parent !== window) new MutationObserver(apply).observe(parent.document.documentElement, { attributes: true, attributeFilter: ["class"] });
    } catch { /* see above */ }
})();

// Arrangement as data-layout: "flat" for a phone in landscape and other low windows, "wide" for a tablet in landscape, otherwise none.
// In a web frame of the main UI the frame may be much higher than the screen, so what counts is the part that can be visible.
(() => {
    const root = document.documentElement, wide = matchMedia("(orientation: landscape) and (min-width: 800px)");
    /** Height that can be visible, and the distance of the frame from the edges of the screen: the main UI already keeps clear of the notch */
    const visible = () => {
        const all = { height: innerHeight, top: 0, left: 0, right: 0 };
        try {
            if (parent === window || !window.frameElement) return all;
            const r = window.frameElement.getBoundingClientRect(), top = Math.min(120, Math.max(0, r.top));
            return { height: Math.min(innerHeight, parent.innerHeight - top), top, left: Math.max(0, r.left), right: Math.max(0, parent.innerWidth - r.right) };
        } catch { return all; /* embedded in a page of another address */ }
    };
    let shown = "";
    const arrange = () => {
        const v = visible(), height = Math.floor(v.height), flat = innerWidth >= 560 && height <= 500 && innerWidth > height;
        const layout = flat ? "flat" : wide.matches ? "wide" : "", now = [layout, flat && [height, v.top, v.left, v.right]].join();
        if (now === shown) return false;
        shown = now;
        if (layout) root.dataset.layout = layout; else delete root.dataset.layout;
        root.toggleAttribute("data-low", flat && height < 350);
        Object.entries({ "visible-height": height, "frame-top": v.top, "frame-left": v.left, "frame-right": v.right }).forEach(([k, n]) => {
            if (flat) root.style.setProperty(`--${k}`, `${n}px`); else root.style.removeProperty(`--${k}`);
        });
        return true;
    };
    arrange();
    addEventListener("resize", arrange); // registered before those of the charts, which then find the new arrangement
    try {
        // The size of the frame may stay the same when the phone is turned. The charts have to know that, too.
        const turned = () => { if (arrange()) dispatchEvent(new Event("resize")); };
        if (parent !== window) {
            parent.addEventListener("resize", turned);
            addEventListener("pagehide", () => parent.removeEventListener("resize", turned));
            addEventListener("pageshow", (e) => { if (e.persisted) { parent.addEventListener("resize", turned); turned(); } });
        }
    } catch { /* see above */ }
})();

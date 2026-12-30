// Records the video tour for the README with the sample data of the page: node video.mjs <base> <folder>
// Needs ffmpeg and a running openHAB with the add-on and the user admin/admin, as started by "ci.sh tour".
// Writes tour.mp4, tour.gif (short, for the README) and tour-sheet.png with one picture of every scene.
import assert from "node:assert/strict";
import { execFile } from "node:child_process";
import { mkdirSync, mkdtempSync, readFileSync, rmSync, statSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { promisify } from "node:util";
const { chromium } = createRequire(import.meta.url)("playwright");
const [base, folder] = process.argv.slice(2);
const FPS = 30, FADE = 0.35, WIDTH = 800, HEIGHT = 1720, PHONE = { width: 380, height: 752 }, TABLET = { width: 1024, height: 640 };
const SCREEN = { x: 20, y: 196, w: 760, h: 1504 }; // the phone in the picture
const COLORS = { dark: ["#05070a", "#f2f4f5"], light: ["#d9ddd8", "#1c211f"] };
mkdirSync(folder, { recursive: true });
const work = mkdtempSync(join(tmpdir(), "tour-")), scenes = [], run = promisify(execFile);
const ffmpeg = (...args) => run("ffmpeg", ["-hide_banner", "-loglevel", "error", "-y", ...args], { maxBuffer: 1e8 });
const pause = (s) => new Promise((r) => setTimeout(r, s * 1000));
const browser = await chromium.launch();

/** Page whose painted frames can be recorded */
const open = async (viewport, theme) => {
    const context = await browser.newContext({ viewport, deviceScaleFactor: 2, locale: "en-US", colorScheme: theme, timezoneId: "Europe/Berlin" });
    await context.addInitScript((t) => { try { localStorage.setItem("openhab.ui:theme.dark", t); } catch { /* blank page */ } }, theme);
    const page = await context.newPage(), devtools = await context.newCDPSession(page), film = { latest: null, frames: null };
    page.on("pageerror", (e) => console.log("page:", e.message));
    devtools.on("Page.screencastFrame", ({ data, metadata, sessionId }) => {
        film.latest = { data, time: metadata.timestamp };
        film.frames?.push(film.latest);
        devtools.send("Page.screencastFrameAck", { sessionId }).catch(() => {});
    });
    await devtools.send("Page.startScreencast", { format: "jpeg", quality: 95, maxWidth: viewport.width * 2, maxHeight: viewport.height * 2 });
    return { page, film };
};
/** Records what happens in the function */
const record = async ({ film }, name, action) => {
    await pause(0.15);
    const from = Date.now() / 1000;
    film.frames = [{ ...film.latest, time: from }];
    await action();
    const to = Date.now() / 1000, frames = film.frames.filter((f, i) => i === 0 || f.time > from);
    film.frames = null;
    const list = frames.map((f, i) => {
        const file = join(work, `${name}-${String(i).padStart(4, "0")}.jpg`);
        writeFileSync(file, Buffer.from(f.data, "base64"));
        return `file '${file}'\nduration ${Math.max(0.001, (frames[i + 1]?.time ?? to) - f.time).toFixed(4)}`;
    });
    writeFileSync(join(work, `${name}.txt`), `${list.join("\n")}\nfile '${join(work, `${name}-${String(frames.length - 1).padStart(4, "0")}.jpg`)}'\n`);
    return { name, seconds: to - from, frames: frames.length };
};

// ---- touching ----
const dot = (page, how, x, y) => page.evaluate(([how, x, y]) => {
    let d = document.getElementById("tour-dot");
    if (!d) {
        d = document.createElement("div");
        d.id = "tour-dot";
        d.style.cssText = "position:fixed;left:-23px;top:-23px;width:46px;height:46px;border-radius:50%;z-index:2147483647;pointer-events:none;opacity:0;box-sizing:border-box;"
            + "background:rgba(255,255,255,.55);border:2px solid #fff;box-shadow:0 0 0 1.5px rgba(0,0,0,.45),0 2px 10px rgba(0,0,0,.4)";
        document.body.append(d);
    }
    if (x !== undefined) d.style.translate = `${x}px ${y}px`;
    d.style.transition = how === "move" ? "none" : "opacity .18s, scale .18s";
    d.style.opacity = how === "gone" ? 0 : 1;
    d.style.scale = how === "near" ? 1.25 : how === "gone" ? 1.4 : 0.85;
}, [how, x, y]);
const middle = async (page, target, x = 0.5, y = 0.5) => {
    const box = await (typeof target === "string" ? page.locator(target).first() : target).boundingBox();
    return [box.x + box.width * x, box.y + box.height * y];
};
const tap = async (page, target, x, y) => {
    const [px, py] = await middle(page, target, x, y);
    await dot(page, "near", px, py);
    await pause(0.4);
    await dot(page, "press");
    await pause(0.14);
    await page.mouse.click(px, py);
    await pause(0.12);
    await dot(page, "gone").catch(() => {}); // the tap may have opened another page
};
const scroll = async (page, to, seconds) => {
    await page.evaluate(([to, ms]) => new Promise((done) => {
        const from = scrollY, t0 = performance.now(), step = (t) => {
            const k = Math.min(1, (t - t0) / ms);
            scrollTo(0, from + (to - from) * (0.5 - 0.5 * Math.cos(k * Math.PI)));
            if (k < 1) requestAnimationFrame(step); else done();
        };
        requestAnimationFrame(step);
    }), [to, seconds * 1000]);
};
const ready = (page, chart) => page.waitForSelector(`${chart}:not(.loading) svg`);
const scene = async (stage, theme, caption, action, short = null) => {
    const clip = await record(stage, `s${scenes.length}`, action);
    scenes.push({ ...clip, theme, caption, short });
    console.log(`${caption}: ${clip.seconds.toFixed(1)} s, ${clip.frames} frames`);
};

// ---- a simple home page, as a new openHAB only shows a hint there ----
const headers = { Authorization: `Basic ${Buffer.from("admin:admin").toString("base64")}`, "Content-Type": "application/json" };
const card = (title, icon, label) => ({ component: "oh-grid-col", config: { width: "50" }, slots: { default: [{ component: "oh-label-card", config: { title, icon, label, fontSize: "22px" } }] } });
const rows = [[["Living Room", "f7:thermometer", "21.5 °C"], ["Lights", "f7:lightbulb", "2 on"]], [["Front Door", "f7:lock", "Locked"], ["Outside", "f7:cloud_sun", "4.2 °C"]]];
await fetch(`${base}/rest/ui/components/ui:page/overview`, { method: "DELETE", headers });
const made = await fetch(`${base}/rest/ui/components/ui:page`, { method: "POST", headers, body: JSON.stringify({
    uid: "overview", component: "oh-layout-page", config: { label: "Overview" }, tags: [], props: {},
    slots: { default: [{ component: "oh-block", config: {}, slots: { default: rows.map((r) => ({ component: "oh-grid-row", config: {}, slots: { default: r.map((c) => card(...c)) } })) } }], masonry: [], grid: [], canvas: [] }
}) });
assert.ok(made.ok, `overview page: ${made.status}`);

// ---- the tour ----
const url = `${base}/waterdashboard/index.html?demo=1&lang=en`;
/** The end card says that these are sample data, so the page does not need to */
const show = async (page, query = "") => {
    await page.goto(url + query);
    await page.addStyleTag({ content: "#message { display: none !important; }" });
    await page.waitForSelector(query.includes("period") ? "#bars:not(.loading) svg" : "#house svg");
    await pause(1.5);
};
const phone = await open(PHONE, "dark"), { page } = phone;
await page.goto(`${base}/`);
await page.waitForTimeout(3500);
const others = page.locator(".navbar a.panel-open:visible, .navbar a[data-panel=right]:visible").last(), tile = page.getByText("Water Dashboard", { exact: true }).first();
await scene(phone, "dark", "Open it from the openHAB Main UI", async () => {
    await pause(0.7);
    await tap(page, others);
    await pause(1);
    const [x, y] = await middle(page, tile, 0.5, -3); // on the picture above the name
    await dot(page, "near", x, y);
    await pause(0.45);
    await dot(page, "press");
    await pause(0.35);
});
await show(page);
await scene(phone, "dark", "See your water flow right now", () => pause(4), [0.3, 3.3]);

await tap(page, '[data-value="history"]');
await ready(page, "#bars");
await pause(0.8);
await scene(phone, "dark", "Browse weeks, months and years", async () => {
    await pause(0.8);
    for (const [period, wait] of [["month", 1.3], ["year", 1.1]]) {
        await tap(page, `#periods [data-value="${period}"]`);
        await pause(wait);
    }
    await tap(page, "#bars", 0.54, 0.7);
    await pause(1.8);
}, [0.3, 6]);
await page.keyboard.press("Escape");
await page.evaluate(() => document.activeElement.blur()); // no frame around the chart
await pause(0.4);
await scene(phone, "dark", "Salt used, and when it was refilled", async () => {
    await scroll(page, 300, 0.6);
    await pause(0.3);
    await tap(page, '#aspects [data-value="salt"]');
    await ready(page, "#bars");
    await pause(0.5);
    await scroll(page, 60, 0.5);
    await pause(0.9);
    await tap(page, "#bars", 0.62, 0.7);
    await pause(1.8);
}, [0.6, 5.2]);

await show(page, "&alerts=1");
await scene(phone, "dark", "Get a hint when something needs attention", () => pause(3.2), [0.2, 2.6]);

const tablets = [await open(TABLET, "dark"), await open(TABLET, "dark")];
await Promise.all([show(tablets[0].page), show(tablets[1].page, "&period=year&aspect=salt")]);
const [upper, lower] = await Promise.all(tablets.map((t, i) => record(t, `t${i}`, () => pause(3))));
scenes.push({ name: upper.name, second: lower.name, seconds: 3, theme: "dark", caption: "Everything at a glance on a tablet", short: null });

// ---- frames with the captions ----
const still = await browser.newPage({ viewport: { width: WIDTH, height: HEIGHT } });
const frame = async (name, theme, caption, holes) => {
    const [ground, ink] = COLORS[theme];
    await still.setContent(`<style>*{box-sizing:border-box}body{margin:0;background:transparent;font-family:system-ui,"Segoe UI",Roboto,sans-serif}
        i{position:absolute;border-radius:36px;box-shadow:0 0 0 3000px ${ground}}h1{position:absolute;z-index:1;inset:0 40px auto;height:${SCREEN.y}px;margin:0;display:grid;place-items:center;text-align:center;font-size:44px;line-height:1.2;font-weight:650;color:${ink};letter-spacing:-.01em;text-wrap:balance}</style>
        <svg width="${WIDTH}" height="${HEIGHT}" style="position:absolute;inset:0"><path fill="${ground}" fill-rule="evenodd" d="M0,0H${WIDTH}V${HEIGHT}H0Z${holes.map(({ x, y, w, h }) => `M${x + 36},${y}h${w - 72}a36,36 0 0 1 36,36v${h - 72}a36,36 0 0 1 -36,36h${72 - w}a36,36 0 0 1 -36,-36v${72 - h}a36,36 0 0 1 36,-36z`).join("")}"/></svg><h1>${caption}</h1>`);
    await still.screenshot({ path: join(work, `${name}.png`), omitBackground: true });
};
const PAIR = [0, 1].map((i) => ({ x: SCREEN.x, y: 420 + i * 530, w: SCREEN.w, h: 476 }));
for (const s of scenes) await frame(s.name, s.theme, s.caption, s.second ? PAIR : [SCREEN]);
const logo = readFileSync(new URL("../doc/logo.svg", import.meta.url), "utf8");
await still.setContent(`<body style="margin:0;height:100vh;display:grid;place-content:center;justify-items:center;text-align:center;background:${COLORS.dark[0]};color:${COLORS.dark[1]};font-family:system-ui,'Segoe UI',Roboto,sans-serif">
    <img width="300" src="data:image/svg+xml;base64,${Buffer.from(logo).toString("base64")}"><h1 style="font-size:64px;margin:56px 0 16px;letter-spacing:-.02em">Water Dashboard</h1><p style="font-size:36px;margin:0;color:#98a2ab">For BWT water softeners in openHAB</p><p style="font-size:26px;margin:90px 0 0;color:#98a2ab">All values are sample data</p>`);
await still.waitForTimeout(200);
await still.screenshot({ path: join(work, "end.png") });
await browser.close();

// ---- putting it together ----
const encode = ["-r", String(FPS), "-c:v", "libx264", "-pix_fmt", "yuv420p"];
await Promise.all(scenes.map(async (s) => {
    const parts = s.second ? [s.name, s.second] : [s.name], holes = s.second ? PAIR : [SCREEN];
    const inputs = parts.flatMap((p) => ["-f", "concat", "-safe", "0", "-i", join(work, `${p}.txt`)]);
    const placed = holes.map(({ x, y, w, h }, i) => `[${i}:v]fps=${FPS},scale=${w}:${h}:flags=lanczos,setsar=1[v${i}];[b${i}][v${i}]overlay=${x}:${y}[b${i + 1}]`).join(";");
    await ffmpeg(...inputs, "-loop", "1", "-i", join(work, `${s.name}.png`), "-filter_complex",
        `color=black:s=${WIDTH}x${HEIGHT}:r=${FPS}[b0];${placed};[b${parts.length}][${parts.length}:v]overlay=0:0,format=yuv420p[out]`,
        "-map", "[out]", "-t", s.seconds.toFixed(3), ...encode, "-crf", "12", "-preset", "veryfast", join(work, `${s.name}.mp4`));
}));
await ffmpeg("-loop", "1", "-i", join(work, "end.png"), "-t", "2.6", ...encode, "-crf", "12", join(work, "end.mp4"));

/** Clips one after the other with a short fade. clips: [file, from, to] */
const join_ = (clips) => {
    const inputs = clips.flatMap(([file, from, to]) => ["-ss", from.toFixed(2), "-t", (to - from).toFixed(2), "-i", join(work, `${file}.mp4`)]);
    let filter = clips.map((_, i) => `[${i}:v]settb=AVTB,setpts=PTS-STARTPTS,fps=${FPS}[c${i}]`).join(";"), at = 0;
    clips.forEach(([, from, to], i) => {
        if (i > 0) filter += `;[${i === 1 ? "c0" : `x${i - 1}`}][c${i}]xfade=duration=${FADE}:offset=${at.toFixed(3)}[x${i}]`;
        at += to - from - FADE;
    });
    return { inputs, filter, last: `x${clips.length - 1}`, seconds: at + FADE };
};
const whole = join_([...scenes.map((s) => [s.name, 0, Math.floor(s.seconds * FPS) / FPS]), ["end", 0, 2.6]]);
const short = join_([...scenes.filter((s) => s.short).map((s) => [s.name, s.short[0], Math.min(s.short[1], s.seconds)]), ["end", 0, 1.8]]);
await Promise.all([
    ffmpeg(...whole.inputs, "-filter_complex", whole.filter, "-map", `[${whole.last}]`, ...encode, "-crf", "20", "-preset", "slow", "-movflags", "+faststart", join(folder, "tour.mp4")),
    // GIF, as animated WebP leaves traces of earlier pictures behind
    ffmpeg(...short.inputs, "-filter_complex", `${short.filter};[${short.last}]fps=12,scale=400:-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=none:diff_mode=rectangle[w]`, "-map", "[w]", "-loop", "0", join(folder, "tour.gif")),
    ...[...scenes, { name: "end", seconds: 2.6 }].map((s) => ffmpeg("-ss", (s.seconds * 0.8).toFixed(2), "-i", join(work, `${s.name}.mp4`), "-frames:v", "1", "-vf", "scale=400:-1:flags=lanczos", join(work, `sheet-${s.name}.png`)))
]);
const pictures = [...scenes.map((s) => s.name), "end"], columns = 4;
await ffmpeg(...pictures.flatMap((n) => ["-i", join(work, `sheet-${n}.png`)]), "-filter_complex",
    `${pictures.map((_, i) => `[${i}:v]pad=iw+16:ih+16:8:8:0x808488[p${i}]`).join(";")};${pictures.map((_, i) => `[p${i}]`).join("")}xstack=inputs=${pictures.length}:fill=0x808488:layout=${pictures.map((_, i) => `${(i % columns) * 416}_${Math.floor(i / columns) * 876}`).join("|")}`,
    "-frames:v", "1", join(folder, "tour-sheet.png"));
rmSync(work, { recursive: true });
const size = (f) => `${(statSync(join(folder, f)).size / 1e6).toFixed(1)} MB`;
console.log(`tour.mp4 ${whole.seconds.toFixed(1)} s, ${size("tour.mp4")}; tour.gif ${short.seconds.toFixed(1)} s, ${size("tour.gif")}`);
assert.ok(statSync(join(folder, "tour.mp4")).size < 8e6 && statSync(join(folder, "tour.gif")).size < 5e6, "files too large");

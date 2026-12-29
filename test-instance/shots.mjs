// Screenshots of the page: node shots.mjs <base> <folder> name=query@width[@tap] …   e.g. day=period=day&theme=dark@360
// Fails on script errors and on content that is too wide.
import { mkdirSync } from "node:fs";
import { createRequire } from "node:module";
const { chromium } = createRequire(import.meta.url)("playwright");
const [base, folder, ...jobs] = process.argv.slice(2);
mkdirSync(folder, { recursive: true });
let problems = 0;
const browser = await chromium.launch();
await Promise.all(jobs.map(async (job) => {
    const [name, rest] = [job.slice(0, job.indexOf("=")), job.slice(job.indexOf("=") + 1)];
    const [query, width = "400", tap] = rest.split("@");
    const page = await browser.newPage({ viewport: { width: Number(width), height: 800 }, locale: "en-GB", timezoneId: process.env.TZ_BROWSER || "Europe/Berlin", reducedMotion: "reduce" });
    page.on("pageerror", (e) => { problems++; console.log(`${name}: ${e.message}`); });
    page.on("console", (m) => { if (m.type() === "error") console.log(`${name}: ${m.text()}`); });
    await page.goto(`${base}/waterdashboard/index.html?${query}`);
    await page.waitForLoadState("networkidle").catch(() => {});
    await page.waitForTimeout(700);
    if (tap) {
        const [selector, x, y] = tap.split(",");
        const box = await page.locator(selector).boundingBox();
        if (x) await page.mouse.click(box.x + box.width * x, box.y + box.height * y); else await page.click(selector);
        await page.waitForTimeout(700);
    }
    const found = await page.evaluate(() => {
        const wide = [...document.querySelectorAll("main *")].filter((e) => e.getBoundingClientRect().width && e.scrollWidth > e.clientWidth + 1 && !(e instanceof SVGElement) && getComputedStyle(e).display !== "inline").map((e) => `${e.tagName}.${e.className}#${e.id} ${e.textContent.slice(0, 30)}`);
        const svg = [...document.querySelectorAll("#house text")].filter((e) => { const b = e.getBBox(); return b.width && (b.x < 0 || b.x + b.width > 360); }).map((e) => `svg text ${e.textContent}`);
        if (document.documentElement.scrollWidth > innerWidth) wide.push("page scrolls sideways");
        return [...wide, ...svg];
    });
    if (found.length) problems++;
    if (found.length) console.log(`${name}: too wide: ${found.join(" | ")}`);
    await page.screenshot({ path: `${folder}/${name}.png`, fullPage: true });
}));
await browser.close();
process.exitCode = problems ? 1 : 0;

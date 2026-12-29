// Checks in a browser: tile, page and REST access, logged out and logged in.
// node test-instance/login.mjs http://localhost:8080 open|locked [screenshot folder]
import { createRequire } from "node:module";
import { saveSession, signIn } from "./signin.mjs";
import assert from "node:assert/strict";
const { chromium } = createRequire(import.meta.url)("playwright");
const [base, mode, shots] = process.argv.slice(2);
const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1200, height: 800 }, locale: "en-US" });
const page = await context.newPage();
page.on("pageerror", (e) => console.log("pageerror", e.message));
const shot = (n) => (shots ? page.screenshot({ path: `${shots}/${mode}-${n}.png` }) : null);
const info = async () => (await page.request.get(`${base}/rest/waterdashboard/info`)).status();
const locked = async () => {
    await page.goto(`${base}/waterdashboard/index.html`);
    await page.waitForFunction(() => !/Loading/.test(document.body.innerText));
    await page.waitForTimeout(1500);
    return page.evaluate(() => /log in/i.test(document.body.innerText));
};
assert.equal(await info(), mode === "open" ? 200 : 401, "REST without login");
assert.equal(await locked(), mode === "locked", "page without login");
await shot("page-logged-out");

await page.goto(`${base}/`);
await page.waitForTimeout(3000);
await shot("main-logged-out");
if (/setupwizard/.test(page.url())) await page.goto(`${base}/`);
// Main UI login: the same redirect it uses itself, with PKCE handled by its own code
await page.evaluate(() => document.querySelector(".panel-left .login-btn, .panel-left a[href*=login], .sidebar .user")?.click());
await page.waitForTimeout(2000);
if (!page.url().includes("/auth")) {
    await page.getByText(/unlock administration|sign in|log in/i).first().click({ force: true });
    await page.waitForURL(/\/auth/);
}
await signIn(page);
await page.waitForTimeout(3000);
await shot("main-logged-in");
assert.ok(await page.evaluate(() => localStorage.getItem("openhab.ui:refreshToken")), "main UI stored its login");
assert.equal(await locked(), false, "page with login");
await shot("page-logged-in");

await page.goto(`${base}/`);
await page.waitForTimeout(3000);
// Tiles are listed in the panel "Other Apps" on the right
await page.evaluate(() => [...document.querySelectorAll(".navbar a.panel-open, .navbar a[data-panel=right]")].at(-1)?.click());
await page.waitForTimeout(1500);
await shot("tile");
const tile = page.getByText("Water Dashboard", { exact: true }).first();
assert.ok(await tile.isVisible(), "tile visible");
const popup = context.waitForEvent("page", { timeout: 5000 }).catch(() => null);
await tile.click();
const opened = (await popup) || page;
await opened.waitForURL(/waterdashboard\/index\.html/, { timeout: 5000 });
await saveSession(context, base);
await browser.close();
console.log(`${mode}: ok`);

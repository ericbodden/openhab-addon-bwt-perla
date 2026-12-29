// Login to the main UI. login.mjs tests it and saves the session, the other scripts go on with that session.
import { existsSync, mkdirSync } from "node:fs";
import { fileURLToPath } from "node:url";

const work = fileURLToPath(new URL("work/", import.meta.url));
const fileOf = (base) => `${work}session-${new URL(base).port}.json`;
export const saveSession = async (context, base) => { mkdirSync(work, { recursive: true }); await context.storageState({ path: fileOf(base) }); };

/** Fills in the login page. Waits for the token instead of the complete page, as the main UI may go on loading for long. */
export const signIn = async (page) => {
    const seen = [], note = (r) => { if (r.request().isNavigationRequest()) seen.push(`${r.request().method()} ${r.status()} ${new URL(r.url()).pathname}`); };
    page.on("response", note);
    try {
        await page.fill("input[name=username]", "admin");
        await page.fill("input[name=password]", "admin");
        await page.click("input[type=submit], button[type=submit]", { noWaitAfter: true });
        await page.waitForURL((u) => !u.pathname.startsWith("/auth"), { waitUntil: "commit", timeout: 60000 });
        await page.waitForFunction(() => localStorage.getItem("openhab.ui:refreshToken"), null, { timeout: 60000 });
    } catch (error) {
        const text = await page.evaluate(() => document.body?.innerText.replace(/\s+/g, " ").slice(0, 300)).catch(() => "?");
        console.log(`login failed at ${page.url().slice(0, 80)}; answers: ${seen.join(", ") || "none"}; page: ${text}`);
        throw error;
    } finally {
        page.off("response", note);
    }
};

/** Page of somebody logged in; logs in only if login.mjs has not done so before */
export const signedInPage = async (browser, base, options) => {
    const file = fileOf(base), known = existsSync(file);
    const context = await browser.newContext({ ...options, ...(known ? { storageState: file } : {}) }), page = await context.newPage();
    if (!known) {
        await page.goto(`${base}/`);
        await page.waitForTimeout(2500);
        if (!page.url().includes("/auth")) await page.getByText(/unlock administration|sign in|log in/i).first().click({ force: true });
        await page.waitForURL(/\/auth/);
        await signIn(page);
        await saveSession(context, base);
    }
    return page;
};

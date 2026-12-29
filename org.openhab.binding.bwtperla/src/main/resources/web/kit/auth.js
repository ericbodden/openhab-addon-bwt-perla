// Reads the REST API with the login of the openHAB main UI, if there is one (same address only).
const KEY = "openhab.ui:refreshToken";
let token = null, validUntil = 0, pending = null;

const stored = () => { try { return localStorage.getItem(KEY); } catch { return null; } };

const refresh = async () => {
    const refreshToken = stored();
    if (!refreshToken) return null;
    const r = await fetch("/rest/auth/token", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
        body: new URLSearchParams({
            grant_type: "refresh_token", client_id: location.origin, redirect_uri: location.origin, refresh_token: refreshToken
        })
    });
    if (!r.ok) return null;
    const answer = await r.json();
    token = answer.access_token;
    validUntil = Date.now() + (answer.expires_in - 60) * 1000;
    return token;
};

/** Current access token or null; simultaneous callers share one request. */
const accessToken = () => {
    if (token && Date.now() < validUntil) return Promise.resolve(token);
    token = null;
    pending ||= refresh().catch(() => null).finally(() => { pending = null; });
    return pending;
};

/** GET /rest/<path> as JSON. Tries without login first, as openHAB may allow reading without one. */
export const getJson = async (path) => {
    const get = (t) => fetch(`/rest/${path}`, {
        headers: { Accept: "application/json", ...(t ? { Authorization: `Bearer ${t}` } : {}) }, cache: "no-store"
    });
    let r = await get(token && Date.now() < validUntil ? token : null);
    if (r.status === 401) {
        token = null;
        const t = await accessToken();
        if (t) r = await get(t);
    }
    if (!r.ok) throw Object.assign(new Error(`HTTP ${r.status}`), { status: r.status });
    return r.json();
};

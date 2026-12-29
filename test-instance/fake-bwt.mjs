// Pretends to be a BWT Perla with the four requests the add-on uses. node fake-bwt.mjs <port> [end.json] [seconds before each answer]
// /control?online=0|1 and /control?set={"RegenerativRemainingDays":5} change its behaviour. The numbers are invented.
import { existsSync, readFileSync } from "node:fs";
import { createServer } from "node:http";
const [port, file] = process.argv.slice(2);
const start = Date.now(), base = file && existsSync(file) ? JSON.parse(readFileSync(file)) : [100000, 78000, 60000, 200];
let online = true, extra = {}, count = 0;
const two = (n) => String(n).padStart(2, "0");
const table = (name, count, value) => Object.fromEntries(Array.from({ length: count }, (_, i) => [`${name}${two(i + 1)}_l`, value(i)]));
const answers = {
    GetCurrentData: () => {
        const used = Math.floor((Date.now() - start) / 60000 * 7); // 420 litres an hour
        return { ActiveErrorIDs: "", ShowError: 0, OutOfService: 0, FirmwareVersion: "2.0212", CurrentFlowrate_l_h: 420,
            BlendedWaterSinceSetup_l: base[0] + used, WaterSinceSetup_l: base[1] + Math.floor(used * 5 / 7), RegenerativSinceSetup_g: base[2], RegenerationCountSinceSetup: base[3],
            WaterTreatedCurrentDay_l: 150 + used, WaterTreatedCurrentMonth_l: 4000, WaterTreatedCurrentYear_l: 60000, HardnessIN_dH: 18, HardnessOUT_dH: 6,
            CapacityColumn1_ml_dH: 100, CapacityColumn2_ml_dH: 0, RegenerativLevel: 64, RegenerativRemainingDays: 71, RegenerationCounterColumn1: base[3], RegenerationCounterColumn2: -1,
            LastRegenerationColumn1: "2026-12-28 04:04:22", LastRegenerationColumn2: "1970-01-01 00:59:59", LastServiceCustomer: "2026-09-13 17:42:36", LastServiceTechnican: "2020-03-05 10:00:00",
            HolidayModeStartTime: 0, DosingSinceSetup_ml: 0, ...extra };
    },
    GetDailyData: () => Object.fromEntries(Array.from({ length: 48 }, (_, i) => { const h = two(Math.floor(i / 2)); return [i % 2 ? `${h}30_${h}59_l` : `${h}00_${h}29_l`, 5]; })),
    GetMonthlyData: () => table("Day", 31, (i) => (i + 1 < new Date().getDate() ? 200 + 10 * (i % 5) : 0)),
    GetYearlyData: () => table("Month", 12, (i) => (i < new Date().getMonth() ? 7000 + 100 * i : 0))
};
createServer((q, r) => {
    const url = new URL(q.url, "http://x"), name = url.pathname.replace("/api/", "");
    if (url.pathname === "/control") {
        if (url.searchParams.has("online")) online = url.searchParams.get("online") === "1";
        if (url.searchParams.has("set")) extra = JSON.parse(url.searchParams.get("set"));
        r.end(`${count} answers`);
    } else if (!online) q.socket.destroy();
    else if (q.headers.authorization !== `Basic ${Buffer.from("user:secret-code").toString("base64")}`) r.writeHead(401).end();
    else if (answers[name] && ++count) r.writeHead(200, { "Content-Type": "application/json" }).end(JSON.stringify(answers[name]()));
    else r.writeHead(404).end();
}).listen(Number(port), "0.0.0.0");

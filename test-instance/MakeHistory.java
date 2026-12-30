import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.rrd4j.ConsolFun;
import org.rrd4j.DsType;
import org.rrd4j.core.RrdDb;
import org.rrd4j.core.RrdDef;
import org.rrd4j.core.RrdMemoryBackendFactory;
import org.rrd4j.core.Sample;

/** Invented counters of the last days as rrd4j files: MakeHistory <folder> <days> <zone>. truth.json has the days, end.json the last counters. */
public class MakeHistory {
    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        ZoneId zone = ZoneId.of(args[2]);
        long begin = LocalDate.now(zone).minusDays(Integer.parseInt(args[1])).atStartOfDay(zone).toEpochSecond(), end = Instant.now().getEpochSecond() / 60 * 60;
        String[] names = { "Water_Total", "Water_Soft", "Salt_Total", "Regenerations", "Salt_Level" };
        double[] factor = { 1, 0.001, 0.001, 1, 0.01 };
        RrdDb[] files = new RrdDb[5];
        for (int i = 0; i < 5; i++) {
            RrdDef def = new RrdDef(names[i], begin - 1, 10);
            def.addDatasource("state", DsType.GAUGE, 600, Double.NaN, Double.NaN);
            ConsolFun f = i == 3 ? ConsolFun.LAST : ConsolFun.AVERAGE; // as openHAB does without and with a unit
            for (int[] a : new int[][] { { 1, 360 }, { 6, 10080 }, { 90, 36500 }, { 360, 43800 }, { 8640, 3650 } }) {
                def.addArchive(f, 0.5, a[0], a[1]);
            }
            files[i] = RrdDb.getBuilder().setRrdDef(def).setBackendFactory(new RrdMemoryBackendFactory()).build();
        }
        Random random = new Random(7);
        double[] total = { 100_000, 78_000, 60_000, 200, 100 };
        TreeMap<LocalDate, double[]> days = new TreeMap<>();
        double sinceRegeneration = 0;
        int running = 0;
        for (long t = begin; t <= end; t += 60) {
            var local = Instant.ofEpochSecond(t).atZone(zone);
            int hour = local.getHour();
            double[] rise = new double[5];
            running = running > 0 ? running - 1 : random.nextDouble() < (hour < 6 ? 0.0005 : hour < 9 || hour > 17 ? 0.03 : 0.012) ? 1 + random.nextInt(7) : 0;
            if (running > 0) {
                rise[0] = 7;
                rise[1] = 5;
                sinceRegeneration += 7;
            }
            if (hour == 3 && local.getMinute() == 10 && sinceRegeneration > 250) {
                rise[2] = 330;
                rise[3] = 1;
                sinceRegeneration = 0;
            }
            double[] day = days.computeIfAbsent(local.toLocalDate(), d -> new double[5]);
            for (int i = 0; i < 5; i++) {
                total[i] = i == 4 ? 100 - ((t - begin + 43_200) / 86_400 % 50) * 1.6 /* changes at noon */ : total[i] + rise[i];
                day[i] = i == 4 ? total[i] : day[i] + rise[i];
                Sample sample = files[i].createSample(t);
                sample.setValue(0, total[i] * factor[i]);
                sample.update();
            }
        }
        for (int i = 0; i < 5; i++) {
            Files.write(out.resolve(names[i] + ".rrd"), files[i].getBytes());
        }
        StringBuilder json = new StringBuilder("{");
        for (Map.Entry<LocalDate, double[]> e : days.entrySet()) {
            json.append(json.length() > 1 ? "," : "").append("\"" + e.getKey() + "\":" + java.util.Arrays.toString(e.getValue()));
        }
        Files.writeString(out.resolve("truth.json"), json + "}");
        Files.writeString(out.resolve("end.json"), java.util.Arrays.toString(total));
    }
}

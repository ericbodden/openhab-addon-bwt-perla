#!/bin/bash
# Tests against a real openHAB in Docker, as run by GitHub Actions. ci.sh items|bare|login|tour (tour records the video)
# Needs the built JAR in target/, Docker, Java 21, Node.js and Playwright with Chromium. Logs and pictures end up in work/report.
set -euo pipefail
cd "$(dirname "$0")"
MODE=${1:?}; NAME=bwt-$MODE; B=http://localhost:8080; WORK=$PWD/work/$NAME; REPORT=$PWD/work/report
IMAGE=openhab/openhab:5.3.0; RRD=org.openhab.persistence.rrd4j-5.3.0.jar
SCENARIO=$([ "$MODE" = bare ] || [ "$MODE" = login ] && echo bare || echo items)
finish() {
    local code=$?
    cp "$WORK/userdata/logs/openhab.log" "$REPORT/$NAME.log" 2>/dev/null || true
    [ $code = 0 ] || { tail -40 "$REPORT/$NAME.log" 2>/dev/null || true; }
    if grep -E ' (ERROR|WARN) .*bwtperla' "$REPORT/$NAME.log" 2>/dev/null; then echo "FAILED: problems in the log"; code=1; fi
    if grep -n 'secret-code' "$REPORT/$NAME.log"; then echo "FAILED: login code in the log"; code=1; fi
    docker rm -f "$NAME" >/dev/null 2>&1 || true
    kill "${FAKE:-0}" 2>/dev/null || true
    exit $code
}
wait_for() { local n=$1; shift; for _ in $(seq "$n"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done; echo "Timeout: $*" >&2; return 1; }
trap finish EXIT
mkdir -p "$REPORT" "$WORK"/{addons,conf/services,conf/persistence,userdata}
cp -r "scenarios/$SCENARIO/." "$WORK/conf/"
printf 'org.openhab.i18n:timezone=Europe/Berlin\norg.openhab.i18n:language=en\norg.openhab.i18n:region=DE\norg.openhab.restauth:allowBasicAuth=true\norg.openhab.restauth:implicitUserRole=%s\n' "$([ "$MODE" = login ] && echo false || echo true)" > "$WORK/conf/services/runtime.cfg"
printf 'package = minimal\nremote = false\n' > "$WORK/conf/services/addons.cfg"
printf 'Strategies {\n    everyMinute : "0 * * * * ?"\n}\nItems {\n    * : strategy = everyMinute\n}\n' > "$WORK/conf/persistence/rrd4j.persist"
JAR=$(ls ../org.openhab.binding.bwtperla/target/org.openhab.binding.bwtperla-*.jar | head -1); OLD=org.openhab.binding.bwtperla-1.0.1.jar
if [ "$MODE" = bare ]; then # update from the version without a dashboard
    curl -sSfL "https://github.com/ericbodden/openhab-addon-bwt-perla/releases/download/v1.0.1/$OLD" -o "$WORK/addons/$OLD"
else cp "$JAR" "$WORK/addons/"; fi
curl -sSfL "https://openhab.jfrog.io/artifactory/libs-release/org/openhab/addons/bundles/org.openhab.persistence.rrd4j/5.3.0/$RRD" -o "$WORK/addons/$RRD"
docker pull -q "$IMAGE" >/dev/null
docker run --rm --entrypoint sh -v "$WORK/userdata:/target" "$IMAGE" -c "cp -r /openhab/dist/userdata/. /target/ && chmod -R a+rwX /target"
if [ "$MODE" = items ]; then
    java -cp "$WORK/addons/$RRD" MakeHistory.java "$WORK/history" 100 Europe/Berlin
    mkdir -p "$WORK/userdata/persistence/rrd4j"; cp "$WORK"/history/*.rrd "$WORK/userdata/persistence/rrd4j/"
fi
chmod -R a+rwX "$WORK" 2>/dev/null || true
node fake-bwt.mjs 9090 "$WORK/history/end.json" & FAKE=$!
docker run -d --name "$NAME" -p 8080:8080 --add-host host.docker.internal:host-gateway \
    -v "$WORK/addons:/openhab/addons" -v "$WORK/conf:/openhab/conf" -v "$WORK/userdata:/openhab/userdata" "$IMAGE" >/dev/null
wait_for 180 curl -sf "$B/rest/"
if [ "$MODE" = bare ]; then
    wait_for 90 sh -c "curl -s http://localhost:9090/control | grep -qE '^[1-9]'"; echo "1.0.1 is running"
    rm "$WORK/addons/$OLD"; sleep 5; cp "$JAR" "$WORK/addons/"
fi
wait_for 90 sh -c "curl -s -o /dev/null -w '%{http_code}' $B/rest/waterdashboard/info | grep -qE '200|401'"
wait_for 60 curl -sf "$B/waterdashboard/index.html"
case $MODE in
items)
    wait_for 60 sh -c "docker exec $NAME /openhab/runtime/bin/client -p habopen 'openhab:users add admin admin administrator' | grep -qiE 'created|added|exist'"
    node check.mjs items $B "$WORK/history/truth.json"
    node shots.mjs $B "$REPORT" 'items-live=lang=de&theme=light@360' 'items-salt=period=total&aspect=salt&lang=de&theme=dark@400' 'items-month=period=month&lang=en@400' \
        'demo-live=demo=1&lang=de&theme=light@400' 'demo-live-dark=demo=1&lang=en&theme=dark@360' 'demo-regeneration=demo=1&regenerating=1&lang=de&theme=light@400' 'demo-regeneration-dark=demo=1&regenerating=1&lang=de&theme=dark@360' 'demo-alerts=demo=1&alerts=1&lang=de&theme=light@360' 'demo-salt-dark=demo=1&period=month&aspect=salt&lang=de&theme=dark@360' 'demo-wide-salt=demo=1&period=year&aspect=salt&lang=de&theme=dark@1200' \
        'doc-live=demo=1&lang=en&theme=light@360' 'doc-year=demo=1&period=year&lang=en&theme=light@360' 'doc-salt=demo=1&period=year&aspect=salt&lang=en&theme=light@360' \
        'demo-week=demo=1&period=week&lang=de&theme=light@400@#bars,0.5,0.4' 'demo-month=demo=1&period=month&lang=en&theme=dark@400' 'demo-year=demo=1&period=year&lang=de&theme=light@400' \
        'demo-salt=demo=1&period=year&aspect=salt&lang=de&theme=light@400' 'demo-total=demo=1&period=total&lang=en&theme=light@360' 'demo-wide=demo=1&lang=de&theme=light@1200' 'demo-wide-year=demo=1&period=year&lang=de&theme=dark@1200' ;;
bare)
    node check.mjs bare $B
    node shots.mjs $B "$REPORT" 'bare-year=period=year&lang=de&theme=light@360' ;;
login)
    node check.mjs locked $B
    wait_for 60 sh -c "docker exec $NAME /openhab/runtime/bin/client -p habopen 'openhab:users add admin admin administrator' | grep -qiE 'created|added|exist'"
    node login.mjs $B locked "$REPORT" ;;
tour)
    wait_for 60 sh -c "docker exec $NAME /openhab/runtime/bin/client -p habopen 'openhab:users add admin admin administrator' | grep -qiE 'created|added|exist'"
    node video.mjs $B "$REPORT" ;;
*) exit 2 ;;
esac
echo "$MODE: all passed"

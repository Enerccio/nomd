#!/bin/bash
# Starts the server (mvn jetty:run of nomd-server) on the screenshot port with the screenshot data folder.
# SHOT_MVN_ARGS: more Maven arguments. Logs: screenshots/.run/app.log. The first start builds the frontend and takes minutes.
# The platform and nomd-protocol come from ~/.m2: install them first when they changed (CLAUDE.md, Commands).
. "$(dirname "$0")/env.sh"
mkdir -p "$SHOT_ROOT/.run" "$NOMD_DATA"
cd "$REPO_ROOT/nomd-server"
MAVEN_OPTS="-Dnomd.data=$NOMD_DATA ${TZ:+-Duser.timezone=$TZ} $MAVEN_OPTS" nohup mvn -DskipTests jetty:run -Djetty.http.port=$SHOT_PORT $SHOT_MVN_ARGS > "$SHOT_ROOT/.run/app.log" 2>&1 &
echo $! > "$SHOT_ROOT/.run/app.pid"
echo "started pid $(cat "$SHOT_ROOT/.run/app.pid"), waiting for $SHOT_URL"
for i in $(seq 1 300); do
  code=$(curl -s -o /dev/null -w '%{http_code}' "$SHOT_URL/" || true)
  if [ "$code" = "200" ] || [ "$code" = "302" ]; then echo "up after ${i}x2s"; exit 0; fi
  sleep 2
done
echo "not up, see $SHOT_ROOT/.run/app.log"; exit 1

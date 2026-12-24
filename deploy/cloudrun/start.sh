#!/bin/sh
# Starts the backend, then nginx (TB-26). Port 8080 opens only when the backend answers, so Cloud Run sends no request
# too early. The container stops when one of the two programs stops.
java -jar /app/app.jar &
java_pid=$!
nginx_pid=

stop() {
    # nginx first: no new request while the backend stops
    [ -n "$nginx_pid" ] && kill -TERM "$nginx_pid" 2>/dev/null
    kill -TERM "$java_pid" 2>/dev/null
}
trap 'stop; wait "$java_pid"; exit 0' TERM INT

until wget -q -O /dev/null http://127.0.0.1:8081/api/twobingo/health 2>/dev/null; do
    if ! kill -0 "$java_pid" 2>/dev/null; then
        echo "The backend stopped before it was ready" >&2
        exit 1
    fi
    sleep 0.2
done

nginx -c /app/nginx.conf -g 'daemon off;' &
nginx_pid=$!

# "sleep" in the background, so that a stop signal is handled at once
while kill -0 "$java_pid" 2>/dev/null && kill -0 "$nginx_pid" 2>/dev/null; do
    sleep 5 &
    wait $!
done
echo "The backend or nginx stopped" >&2
stop
exit 1

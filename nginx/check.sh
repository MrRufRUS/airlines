#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
base=https://airlines.local/api/v1
client=(curl --noproxy '*' --cacert nginx/certs/airlines.crt --max-time 15 -fsS)
headers=$(mktemp)
restart=false
cleanup() {
    rm -f "$headers"
    if [[ $restart == true ]]; then
        docker compose start app2
    fi
}
trap cleanup EXIT

declare -A names
for app in app1 app2 app3; do
    ip=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$(docker compose ps -q "$app")")
    names["$ip:8080"]=$app
    echo "$app $ip"
done

http_address=$(docker compose port nginx 80)
url="http://airlines.local:${http_address##*:}/api/v1/flights?page=0"
redirect=$("${client[@]}" -o /dev/null -w '%{http_code} %{redirect_url}' "$url")
echo "$redirect"
[[ $redirect == "308 $base/flights?page=0" ]]

check_routes() {
    local route=$1 expected=$2 upstream app status
    shift 2
    local -A counts=()
    for i in {1..9}; do
        status=$("${client[@]}" -o /dev/null -D "$headers" -w '%{http_code}' "$@" "$base/$route")
        [[ $status == 200 ]]
        upstream=$(awk 'tolower($1)=="x-upstream:" {sub(/\r$/, "", $NF); print $NF}' "$headers")
        app=${names[$upstream]}
        counts[$app]=$((${counts[$app]:-0} + 1))
        echo "$route $status $app"
    done
    [[ ${#counts[@]} == "$expected" && ${counts[app1]:-0} -gt 0 && ${counts[app3]:-0} -gt 0 ]]
    if [[ $expected == 2 ]]; then
        [[ ${counts[app2]:-0} == 0 ]]
    fi
}

check_routes flights 3
email="lab7-$(cat /proc/sys/kernel/random/uuid)@example.com"
credentials=$(jq -nc --arg email "$email" '{email:$email,password:"Lab7CheckPassword123!"}')
json=(-H 'Content-Type: application/json')
"${client[@]}" "${json[@]}" -d "$(jq -c '. + {fullName:"LAB SEVEN"}' <<< "$credentials")" "$base/auth/register" >/dev/null
token=$("${client[@]}" "${json[@]}" -d "$credentials" "$base/auth/login" | jq -er .accessToken)
auth=(-H "Authorization: Bearer $token")
check_routes me/bookings 3 "${auth[@]}"

create() {
    local route=$1 body=$2 id location
    shift 2
    id=$("${client[@]}" "${auth[@]}" "${json[@]}" "$@" -D "$headers" -d "$body" "$base/$route" | jq -er .id)
    grep -Eq '^HTTP/[^ ]+ 201' "$headers"
    location=$(awk 'tolower($1)=="location:" {sub(/\r$/, "", $2); print $2}' "$headers")
    [[ $location == "$base/$route/$id" ]]
    echo "201 $location" >&2
    echo "$id"
}

flight=$(create flights "$(jq -nc --arg departure "$(date -u -d '+7 days' +%FT%TZ)" \
    --arg arrival "$(date -u -d '+7 days +2 hours' +%FT%TZ)" \
    '{flightNumber:"LAB7",departureICAO:"UUEE",arrivalICAO:"ULLI",departureTime:$departure,arrivalTime:$arrival,capacity:10}')")
booking=$(create me/bookings "{\"flightId\":$flight,\"price\":1500,\"seatNumber\":\"1A\",\"serviceClass\":\"ECONOMY\"}" \
    -H "Idempotency-Key: $(cat /proc/sys/kernel/random/uuid)")
for i in {1..30}; do
    total=$("${client[@]}" "${auth[@]}" "$base/me/notifications" | jq -er .total)
    [[ $total == 1 ]] && break
    sleep 1
done
[[ $total == 1 ]]
echo "Booking $booking: $total notification"

group=$(docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh \
    --bootstrap-server localhost:9092 --describe --group notifications)
echo "$group"
[[ $(awk '$2=="booking-events" && $7!="-" {print $7}' <<< "$group" | sort -u | wc -l) == 3 ]]

restart=true
docker compose stop app2
check_routes flights 2
docker compose start --wait app2
restart=false
echo "Lab 7 checks passed"

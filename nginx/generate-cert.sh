#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
umask 077
mkdir -p certs
if [[ -f certs/airlines.key && -f certs/airlines.crt ]]; then
    openssl x509 -in certs/airlines.crt -noout -checkend 0 -checkhost airlines.local
    exit
fi
if [[ -e certs/airlines.key || -e certs/airlines.crt ]]; then
    echo "Incomplete certificate pair in nginx/certs" >&2
    exit 1
fi

openssl req -x509 -newkey rsa:2048 -nodes -days 365 \
    -subj '/CN=airlines.local' -addext 'subjectAltName=DNS:airlines.local' \
    -keyout certs/airlines.key -out certs/airlines.crt

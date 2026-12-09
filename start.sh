#!/usr/bin/env bash
set -e

mkdir -p /var/run/tailscale /tmp/tailscale

/usr/sbin/tailscaled \
  --tun=userspace-networking \
  --socks5-server=127.0.0.1:1055 \
  --socket=/var/run/tailscale/tailscaled.sock \
  --state=/tmp/tailscale/tailscaled.state &
sleep 3

tailscale --socket=/var/run/tailscale/tailscaled.sock up --authkey="${TS_AUTHKEY}"
sleep 5

exec java -Dserver.port=8081 -Dserver.address=0.0.0.0 -DsocksProxyHost=127.0.0.1 -DsocksProxyPort=1055 -jar app.jar

#!/usr/bin/env bash
set -e

# Tailscale Userspace Networking + SOCKS5 프록시 (127.0.0.1:1055) 실행
/usr/sbin/tailscaled --tun=userspace-networking --socks5-server=127.0.0.1:1055 &
sleep 2

# 환경변수로 전달된 인증 키로 Tailscale 연결
tailscale up --authkey="${TS_AUTHKEY}"
sleep 10

# Spring Boot (포트 8081) 실행
exec java -Dserver.port=8081 -Dserver.address=0.0.0.0 -DsocksProxyHost=127.0.0.1 -DsocksProxyPort=1055 -jar app.jar

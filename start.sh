#!/usr/bin/env bash
set -e

export LANG=ko_KR.UTF-8
export LC_ALL=ko_KR.UTF-8

# 1. 쓰기 가능한 /tmp 아래에 소켓 및 상태 디렉터리 생성
mkdir -p /tmp/tailscale

# 2. Tailscale Userspace Networking + SOCKS5 프록시 (127.0.0.1:1055) 실행
/usr/sbin/tailscaled \
  --tun=userspace-networking \
  --socks5-server=127.0.0.1:1055 \
  --socket=/tmp/tailscale/tailscaled.sock \
  --state=/tmp/tailscale/tailscaled.state &
sleep 3

# 3. 환경변수로 전달된 인증 키로 Tailscale 연결
tailscale --socket=/tmp/tailscale/tailscaled.sock up --authkey="${TS_AUTHKEY}"
sleep 5

# 4. Spring Boot (포트 8081) 실행
exec java \
  -Dfile.encoding=UTF-8 \
  -Dsun.jnu.encoding=UTF-8 \
  -Dserver.port=8081 \
  -Dserver.address=0.0.0.0 \
  -DsocksProxyHost=127.0.0.1 \
  -DsocksProxyPort=1055 \
  -jar app.jar

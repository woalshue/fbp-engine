FROM nodered/node-red:latest-20

# 루트 권한으로 패키지 설치 진행
USER root

# 시스템 경로(/usr/src/node-red)에 패키지 설치
# 이렇게 하면 /data 볼륨 마운트와 상관없이 패키지가 유지됩니다.
RUN cd /usr/src/node-red &&     npm install --no-audit --no-update-notifier --no-fund     node-red-contrib-influxdb@~0.7.0     node-red-contrib-modbus@~5.45.0     node-red-dashboard@~3.6.0

# 설치 완료 후 보안을 위해 다시 node-red 사용자로 전환
USER node-red

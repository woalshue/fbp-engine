# FBP IoT Engine

Flow-Based Programming(FBP) 패러다임으로 IoT 센서 데이터를 처리하는 Java 기반 런타임 엔진입니다.
JSON으로 플로우를 정의하면, 노드와 연결(Wire)로 구성된 데이터 파이프라인이 실시간으로 실행됩니다.

---

## 목차

- [아키텍처 개요](#아키텍처-개요)
- [주요 기능](#주요-기능)
- [기술 스택](#기술-스택)
- [프로젝트 구조](#프로젝트-구조)
- [시작하기](#시작하기)
- [Docker 인프라](#docker-인프라)
- [환경변수](#환경변수)
- [REST API](#rest-api)
- [플로우 정의 형식](#플로우-정의-형식)
- [샘플 플로우](#샘플-플로우)
- [분산 모드](#분산-모드)

---

## 아키텍처 개요

```
┌──────────────────────────────────────────────────────────┐
│                     FBP IoT Engine                       │
│                                                          │
│  ┌─────────────┐    ┌──────────────┐  ┌──────────────┐  │
│  │  FlowEngine │    │  FlowManager │  │FlowPatch     │  │
│  │  (워커 스레드) │    │  (CRUD)      │  │Manager(핫패치)│  │
│  └──────┬──────┘    └──────────────┘  └──────────────┘  │
│         │                                                 │
│  ┌──────▼──────┐    ┌──────────────┐  ┌──────────────┐  │
│  │  Flow       │    │  HTTP API    │  │  Metrics     │  │
│  │  Node ─Wire─│    │  Server      │  │  Collector   │  │
│  │  Node ─Wire─│    │  (:8080)     │  │  (InfluxDB)  │  │
│  └─────────────┘    └──────────────┘  └──────────────┘  │
└──────────────────────────────────────────────────────────┘
         │                    │                    │
    [Mosquitto]          [REST Client]        [InfluxDB]
    MQTT Broker                               Grafana
```

각 **노드**는 메시지를 받아 처리 후 다음 노드로 전달하고, **Wire(연결)**는 노드 간 메시지 큐 역할을 합니다.
플로우는 실행 중에도 노드·연결 추가/제거가 가능한 **핫패치**를 지원합니다.

---

## 주요 기능

| 기능 | 설명 |
|---|---|
| **플로우 기반 처리** | JSON으로 노드와 연결을 정의하여 데이터 파이프라인 구성 |
| **다양한 노드 타입** | MQTT, Modbus, 필터, 라우터, 집계, 알림 등 20종 이상 |
| **핫패치** | 플로우 중단 없이 런타임에 노드·연결 추가/제거/설정 변경 |
| **백프레셔 제어** | Block / Drop Oldest / Drop Newest / Overflow Buffer 전략 |
| **분산 모드** | 여러 엔진 인스턴스에 플로우 노드를 분산 배치, MQTT로 통신 |
| **메트릭 수집** | 노드별 처리량·에러율·지연, Wire 큐 적체량을 InfluxDB에 기록 |
| **변경 이력 & 롤백** | 패치 이력 관리 및 특정 revision으로 롤백 |
| **플러그인 시스템** | JAR 기반 외부 노드 플러그인 로딩 |
| **REST API** | 플로우·노드·연결·메트릭 전반을 HTTP로 제어 |

---

## 기술 스택

- **Java 21** / Maven
- **Eclipse Paho MQTT v5** — MQTT 통신
- **Jackson** — JSON/YAML 파싱
- **InfluxDB Client Java 7.0** — 시계열 메트릭 저장
- **JLine 3** — CLI 인터페이스
- **Lombok** — 보일러플레이트 코드 제거
- **SLF4J + Logback** — 로깅
- **JUnit 5 / Mockito / AssertJ / Testcontainers** — 테스트

**인프라 (Docker)**

| 서비스 | 이미지 | 포트 | 용도 |
|---|---|---|---|
| InfluxDB | influxdb:2.7 | 8086 | 시계열 메트릭 저장 |
| Mosquitto | eclipse-mosquitto:2.0 | 1883, 9001 | MQTT 브로커 |
| Grafana | grafana/grafana:10.2.0 | 3000 | 메트릭 시각화 |
| Node-RED | nodered/node-red:latest-20 | 1880 | 시각적 플로우 편집 |
| Modbus Simulator | oitc/modbus-server | 1502 | Modbus TCP 시뮬레이터 |

---

## 프로젝트 구조

```
fbp-engine/
├── src/
│   └── main/java/com/fbp/engine/
│       ├── api/          # HTTP API 핸들러 (FlowHandler, NodeHandler 등)
│       ├── core/         # 핵심 엔진 (FlowEngine, Flow, Connection, Node 인터페이스)
│       ├── engine/       # 런타임 관리 (FlowManager, FlowPatchManager, EngineDiscoveryService)
│       ├── metrics/      # InfluxDB 메트릭 수집 및 집계
│       ├── node/         # 노드 구현체 (20종 이상)
│       ├── parser/       # JSON 플로우 파서
│       ├── plugin/       # 플러그인 로더
│       ├── protocol/     # Modbus TCP 클라이언트
│       └── runner/       # 진입점 (Main.java, FbpCli.java)
├── config/
│   ├── smart-building.json    # 스마트 빌딩 센서 모니터링 샘플 플로우
│   ├── distributed-flow.json  # 분산 모드 샘플 플로우
│   └── health-check.json      # 헬스체크 샘플 플로우
├── docker/
│   ├── docker-compose.yml     # 인프라 전체 구성
│   ├── .env.example           # 환경변수 템플릿
│   ├── grafana/               # Grafana provisioning 설정
│   ├── mosquitto/             # Mosquitto 설정
│   └── nodered/               # Node-RED Dockerfile
└── pom.xml
```

---

## 시작하기

### 사전 준비

- Java 21+
- Maven 3.8+
- Docker & Docker Compose

### 1. 저장소 클론

```bash
git clone <repository-url>
cd fbp-engine
```

### 2. 인프라 실행

```bash
cd docker
cp .env.example .env
# .env 파일을 열어 실제 값 입력
docker compose up -d
```

`.env` 설정 예시:

```env
INFLUXDB_ADMIN_USER=admin
INFLUXDB_ADMIN_PASSWORD=your_password
INFLUXDB_ORG=iot-lab
INFLUXDB_BUCKET=sensor_data
INFLUXDB_ADMIN_TOKEN=your_token
GF_SECURITY_ADMIN_USER=admin
GF_SECURITY_ADMIN_PASSWORD=your_password
TZ=Asia/Seoul
```

### 3. 엔진 빌드 및 실행

```bash
cd ..  # 프로젝트 루트로 이동
mvn package -DskipTests

# 단일 엔진 모드
java -jar target/fbp-engine-1.0-SNAPSHOT.jar

# 환경변수로 포트 및 InfluxDB 설정
FBP_PORT=8080 \
INFLUX_URL=http://localhost:8086 \
INFLUX_TOKEN=your_token \
INFLUX_ORG=fbp \
java -jar target/fbp-engine-1.0-SNAPSHOT.jar
```

엔진이 정상 실행되면 아래 메시지가 출력됩니다:

```
FBP IoT Engine 시작 - port=8080
```

### 4. 테스트

```bash
mvn test
```

---

## Docker 인프라

인프라 설정 파일은 `docker/` 디렉토리에 위치합니다.

```
docker/
├── docker-compose.yml       # 전체 서비스 정의
├── .env.example             # 환경변수 템플릿 (복사 후 값 입력)
├── grafana/
│   └── provisioning/
│       └── datasources/
│           └── influxdb.yml # InfluxDB 데이터소스 자동 등록
├── mosquitto/
│   └── config/
│       └── mosquitto.conf   # MQTT 브로커 설정 (익명 허용, WebSocket 활성화)
└── nodered/
    ├── Dockerfile           # node-red-contrib-influxdb, modbus, dashboard 패키지 포함
    └── settings.js          # Node-RED 기본 설정
```

### 서비스별 역할

| 서비스 | 접속 주소 | 역할 |
|---|---|---|
| InfluxDB | `http://localhost:8086` | FBP 엔진이 메트릭을 기록하는 시계열 DB |
| Mosquitto | `tcp://localhost:1883` / `ws://localhost:9001` | MQTT 브로커 (노드 간 메시지 전달, 분산 모드 통신) |
| Grafana | `http://localhost:3000` | InfluxDB 메트릭 시각화 대시보드 |
| Node-RED | `http://localhost:1880` | 시각적 플로우 편집 및 센서 시뮬레이션 |
| Modbus Simulator | `localhost:1502` | Modbus TCP 장치 시뮬레이터 |

### 환경변수 설정 (`.env`)

`docker/.env.example`을 복사해서 실제 값을 채웁니다.

```bash
cd docker
cp .env.example .env
```

| 변수 | 설명 |
|---|---|
| `INFLUXDB_ADMIN_USER` | InfluxDB 관리자 계정 |
| `INFLUXDB_ADMIN_PASSWORD` | InfluxDB 관리자 비밀번호 |
| `INFLUXDB_ORG` | InfluxDB 조직명 |
| `INFLUXDB_BUCKET` | InfluxDB 기본 버킷명 |
| `INFLUXDB_ADMIN_TOKEN` | InfluxDB API 인증 토큰 (FBP 엔진의 `INFLUX_TOKEN`에 동일 값 사용) |
| `GF_SECURITY_ADMIN_USER` | Grafana 관리자 계정 |
| `GF_SECURITY_ADMIN_PASSWORD` | Grafana 관리자 비밀번호 |
| `TZ` | Node-RED 타임존 (기본: `Asia/Seoul`) |

### 주요 Docker 명령어

```bash
# 인프라 전체 시작
cd docker
docker compose up -d

# 서비스 상태 확인
docker compose ps

# 특정 서비스 로그 확인
docker compose logs -f influxdb
docker compose logs -f mosquitto

# 전체 중지
docker compose down

# 데이터 볼륨 포함 완전 초기화
docker compose down -v
```

### FBP 엔진과 연결

Docker 인프라가 실행된 상태에서 아래 환경변수로 FBP 엔진이 각 서비스에 연결됩니다.

```bash
INFLUX_URL=http://localhost:8086     # InfluxDB
INFLUX_TOKEN=<INFLUXDB_ADMIN_TOKEN>  # .env의 INFLUXDB_ADMIN_TOKEN과 동일
INFLUX_ORG=<INFLUXDB_ORG>
# MQTT는 플로우 정의 내 brokerUrl: "tcp://localhost:1883" 으로 지정
# Modbus는 플로우 정의 내 host/port 로 지정
```

---

## 환경변수

### FBP 엔진

| 변수 | 기본값 | 설명 |
|---|---|---|
| `FBP_PORT` | `8080` | HTTP API 서버 포트 |
| `FBP_ENGINE_ID` | (없음) | 분산 모드 엔진 식별자. 설정 시 분산 모드 활성화 |
| `FBP_SYSTEM_BROKER` | (없음) | 분산 모드 MQTT 브로커 URL |

### InfluxDB 연결

| 변수 | 기본값 | 설명 |
|---|---|---|
| `INFLUX_URL` | `http://localhost:8086` | InfluxDB 주소 |
| `INFLUX_TOKEN` | (없음) | 인증 토큰 |
| `INFLUX_ORG` | `fbp` | 조직명 |
| `INFLUX_BUCKET` | `fbp-metrics` | 기본 버킷 |
| `INFLUX_BATCH_SIZE` | `1000` | 배치 쓰기 크기 |
| `INFLUX_FLUSH_INTERVAL_MS` | `1000` | 플러시 주기 (ms) |
| `INFLUX_SAMPLE_RATE` | `10` | sensor_raw 샘플링 (N개 중 1개 기록) |

### InfluxDB 버킷 구성

| 버킷 | 보존 | 저장 데이터 |
|---|---|---|
| `fbp-raw` | 7일 | sensor_raw, node_stats, wire_stats |
| `fbp-stats-1m` | 30일 | 1분 집계 통계 |
| `fbp-stats-1h` | 1년 | 1시간 집계 통계 |
| `fbp-stats-1d` | 영구 | 1일 집계 통계 |
| `fbp-events` | 영구 | 플로우 이벤트 이력 |
| `fbp-metrics` | 10일 | 엔진·플로우 상태 메트릭 |

---

## REST API

기본 URL: `http://localhost:8080`

### 플로우 관리

| 메서드 | 경로 | 설명 |
|---|---|---|
| `GET` | `/flows` | 배포된 플로우 목록 조회 |
| `POST` | `/flows` | 새 플로우 배포 |
| `GET` | `/flows/{id}` | 플로우 상태 상세 조회 |
| `DELETE` | `/flows/{id}` | 플로우 중지 및 삭제 |
| `POST` | `/flows/{id}/start` | 플로우 시작 |
| `POST` | `/flows/{id}/stop` | 플로우 중지 |
| `POST` | `/flows/{id}/restart` | 플로우 재시작 |
| `PATCH` | `/flows/{id}` | 플로우 전체 핫패치 |

### 런타임 핫패치

| 메서드 | 경로 | 설명 |
|---|---|---|
| `GET` | `/flows/{id}/nodes` | 노드 목록 조회 |
| `POST` | `/flows/{id}/nodes` | 노드 추가 |
| `DELETE` | `/flows/{id}/nodes/{nodeId}` | 노드 제거 |
| `PATCH` | `/flows/{id}/nodes/{nodeId}/config` | 노드 설정 변경 |
| `GET` | `/flows/{id}/wires` | 연결 목록 조회 |
| `POST` | `/flows/{id}/wires` | 연결 추가 |
| `DELETE` | `/flows/{id}/wires/{wireId}` | 연결 제거 |

### 이력 & 롤백

| 메서드 | 경로 | 설명 |
|---|---|---|
| `GET` | `/flows/{id}/history` | 변경 이력 조회 |
| `POST` | `/flows/{id}/rollback` | 특정 revision으로 롤백 |

### 메트릭 & 모니터링

| 메서드 | 경로 | 설명 |
|---|---|---|
| `GET` | `/health` | 엔진 헬스체크 |
| `GET` | `/flows/{id}/metrics` | 플로우 메트릭 |
| `GET` | `/flows/{id}/cross-engine-stats` | 분산 연결 처리량·지연 통계 |
| `GET` | `/stats` | 시스템 전체 통계 |
| `GET` | `/engines` | 발견된 엔진 목록 (분산 모드) |

### 사용 예시

```bash
# 플로우 배포
curl -X POST http://localhost:8080/flows \
  -H "Content-Type: application/json" \
  -d @config/smart-building.json

# 플로우 목록 조회
curl http://localhost:8080/flows

# 노드 추가 (핫패치)
curl -X POST http://localhost:8080/flows/smart-building/nodes \
  -H "Content-Type: application/json" \
  -H "X-User-Id: admin" \
  -d '{"id":"new-logger","type":"LogNode","config":{}}'

# revision 2로 롤백
curl -X POST http://localhost:8080/flows/smart-building/rollback \
  -H "Content-Type: application/json" \
  -d '{"revision":"2"}'
```

---

## 플로우 정의 형식

플로우는 JSON 파일로 정의합니다.

```json
{
  "id": "flow-id",
  "name": "플로우 이름",
  "transport": {
    "type": "mqtt",
    "broker": "tcp://localhost:1883",
    "qos": 1
  },
  "nodes": [
    {
      "id": "node-id",
      "type": "노드타입",
      "engine": "engine-a",
      "config": { }
    }
  ],
  "connections": [
    {
      "from": "source-node:out",
      "to": "target-node:in"
    }
  ]
}
```

- `transport` 생략 시 로컬 인메모리 큐로 동작합니다.
- `engine` 필드는 분산 모드에서 해당 노드를 실행할 엔진을 지정합니다.

### 주요 노드 타입

| 분류 | 노드 타입 |
|---|---|
| 입력 | `MqttSubscriberNode`, `ModbusReaderNode`, `TimerNode`, `GeneratorNode` |
| 출력 | `MqttPublisherNode`, `ModbusWriterNode`, `LogNode`, `PrintNode`, `FileWriterNode` |
| 처리 | `FilterNode`, `ThresholdFilterNode`, `TransformNode`, `RuleNode`, `CompositeRuleNode` |
| 라우팅 | `DynamicRouterNode`, `SplitNode`, `MergeNode` |
| 집계 | `CounterNode`, `CollectorNode`, `TimeWindowRuleNode` |
| 기타 | `AlertNode`, `DelayNode`, `ErrorHandlerNode`, `DeadLetterNode`, `HealthCheckerNode` |

---

## 샘플 플로우

### 스마트 빌딩 센서 모니터링 (`config/smart-building.json`)

MQTT로 빌딩 센서 데이터를 수신하여 온도·습도를 분리 처리하고, 임계값 초과 시 Modbus 제어 및 알림을 발송합니다.

```
MqttSubscriber → DynamicRouter ─┬→ ThresholdFilter(온도) → ModbusWriter
                                └→ ThresholdFilter(습도) → MqttPublisher
                                                         → AlertNode
```

### 헬스체크 플로우 (`config/health-check.json`)

5초 주기로 엔진 상태를 확인하고 로그로 출력합니다.

```
TimerNode(5s) → HealthCheckerNode → LogNode
```

### 분산 플로우 (`config/distributed-flow.json`)

노드를 두 엔진(`engine-a`, `engine-b`)에 분산 배치하고, MQTT 브릿지 연결로 메시지를 전달합니다.

```
[engine-a] MqttSubscriber ──MQTT Bridge──→ [engine-b] ThresholdFilter → LogNode
```

---

## 분산 모드

여러 엔진 인스턴스를 실행하여 플로우 노드를 분산 배치할 수 있습니다.

```bash
# Engine A 실행
FBP_ENGINE_ID=engine-a \
FBP_PORT=8080 \
FBP_SYSTEM_BROKER=tcp://localhost:1883 \
java -jar target/fbp-engine-1.0-SNAPSHOT.jar

# Engine B 실행
FBP_ENGINE_ID=engine-b \
FBP_PORT=8081 \
FBP_SYSTEM_BROKER=tcp://localhost:1883 \
java -jar target/fbp-engine-1.0-SNAPSHOT.jar
```

- 엔진 간 통신은 Mosquitto MQTT 브로커를 통해 이루어집니다.
- `EngineDiscoveryService`가 MQTT retained 메시지로 엔진을 자동 탐색합니다.
- 크로스 엔진 연결은 `MQTT Bridge Connection`으로 자동 생성됩니다.
- `GET /engines`로 현재 발견된 엔진 목록과 상태를 확인할 수 있습니다.

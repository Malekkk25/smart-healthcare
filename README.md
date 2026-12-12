# Nabd

SOC (Service Oriented Computing) course project, built by a team of two: a connected-health platform based on a service-oriented architecture (SOAP, REST, GraphQL, gRPC, emergency workflow orchestration and AI triage).

## Services

| Service | Role | Port | Part | Status |
|---|---|---|---|---|
| `gateway` | Entry gateway: JWT, roles, correlation-id, CORS, rate limiting | 8080 | A | delivered |
| `soap-ehr` | Electronic health record and CNAM billing (SOAP) | 8081 | A | delivered |
| `rest-portal` | Patient portal: appointments, prescriptions, ambulances, emergencies (REST) | 8082 | A | delivered |
| `graphql-dashboard` | Doctor dashboard (GraphQL, subscription) | 8083 | B | delivered |
| `grpc-telemetry` | Telemetry, NEWS2 score and alerts (gRPC) | 9090 | B | delivered |
| `orchestrator` | Emergency workflow: saga, retries, degraded mode, SSE | 8085 | B | delivered |
| `ai-triage` | Risk score and record summary (AI with fallback) | 8086 | B | delivered |
| `web-client` | Web interface (React) | 3000 | A | delivered |

Documents (written in French):

- [`docs/RAPPORT_FINAL.md`](docs/RAPPORT_FINAL.md): project review (choices, innovations, tests, limits).
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md): architecture, emergency workflow and behavior during failures (diagrams).
- [`docs/DEMO.md`](docs/DEMO.md): 5-minute demonstration scenario.
- [`docs/RAPPORT_PERSONNE_B.md`](docs/RAPPORT_PERSONNE_B.md): handover report to person B (state before part 2 was implemented).
- [`contracts/conventions.md`](contracts/conventions.md): identifiers, JWT, errors, dataset, ports.
- [`contracts/`](contracts/): `ehr.wsdl`, `portal.openapi.yaml` (A), `dashboard.graphql`, `workflow-api.md`, `telemetry.proto` (B).
- [`tools/sensor-simulator/`](tools/sensor-simulator/README.md): sensor simulator (4 reproducible scenarios).

## Structure

```
contracts/                    Interface contracts (WSDL, OpenAPI, conventions, dataset)
docs/                         Reports and documentation
infra/postgres/               PostgreSQL initialization (one database per service)
services/                     One folder per service
tools/                        Sensor simulator, stubs, end-to-end and failure tests
web-client/                   React web client
```

## Getting started

```bash
cp .env.example .env     # then fill in POSTGRES_PASSWORD, JWT_SECRET, DEMO_PASSWORD and EHR_SERVICE_PASSWORD
docker compose up -d --build
```

The first start compiles the Java services inside Docker (several minutes). Then:

- Web client: <http://localhost:3000>
- Gateway: <http://localhost:8080>
- REST portal Swagger UI: <http://localhost:8082/swagger-ui.html>
- SOAP service WSDL: <http://localhost:8081/ws/ehr?wsdl> (SOAP calls require a WS-Security header: go through the Gateway, which adds it)

Demo accounts (password: `DEMO_PASSWORD` from the `.env` file): `patient1` (PAT-000002), `patient2` (PAT-000004), `medecin`, `admin`.

## Observability (`observability` profile)

```bash
docker compose --profile observability up -d     # Prometheus: http://localhost:9091 · Grafana: http://localhost:3001
```

Grafana (account `admin`, password `GRAFANA_PASSWORD` from `.env`) automatically loads the "Nabd - services" dashboard: availability, requests per second, 5xx errors, p95 latency, 4xx rejections, JVM memory. The `correlation-id` appears in each service's logs.

## Testing

```bash
bash tools/smoke-test-a.sh     # security, REST, FHIR, SOAP, emergencies, through the Gateway
bash tools/smoke-test-b.sh     # emergency chain: sensors -> alert -> 4 steps -> record sent to the doctor
bash tools/chaos-demo.sh       # stops SOAP, GraphQL, AI and then REST during an intervention
```

Demo: `bash tools/reset-demo.sh`, then see [`docs/DEMO.md`](docs/DEMO.md).

Continuous integration: `.github/workflows/ci.yml` (tests for all services, client build, contracts, docker-compose).

Unit tests (JUnit, in Docker, no Maven install needed):

```bash
docker run --rm -v "$PWD:/repo" -v sh-m2cache:/root/.m2 -w /repo/services/rest-portal maven:3.9-eclipse-temurin-17 mvn -B test
```

(replace `rest-portal` with `gateway` or `soap-ehr`).

## Name glossary

The project is called **Nabd** ("pulse" in Arabic). Components, classes and operations use English names that describe their role.

| Component | Role | Technology |
|---|---|---|
| `gateway` | entry point: JWT, roles, rate limiting | Spring Cloud Gateway |
| `soap-ehr` | electronic health record and CNAM entitlements | SOAP |
| `rest-portal` | patient portal: appointments, prescriptions, emergencies, doctor's agenda | REST |
| `graphql-dashboard` | doctor dashboard | GraphQL |
| `grpc-telemetry` | vital signs, NEWS2 score, alerts | gRPC |
| `orchestrator` | emergency workflow (like an emergency call center) | orchestrator |
| `ai-triage` | risk score and record summary | AI service |
| `sensor-simulator` | virtual sensors | simulator |
| `web-client` | web interface | React |

Main operations: `checkCoverage`, `submitClaim`, `getCareHistory`, `compareBenefits` (SOAP);
`patients`, `patient`, `alertCreated` (GraphQL); `StreamVitals`, `SubscribeAlerts` (gRPC);
`/agenda`, `/slots`, `/emergency/dispatch` (REST).

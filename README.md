# Spring Boot: Monitoring, Health Checks & Deployment

A production-ready demo application showcasing Spring Boot Actuator, Micrometer metrics, custom health indicators, Kubernetes probes, Docker deployment, and distributed tracing.

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        LOCAL DEMO STACK                         │
│                                                                 │
│  ┌──────────────────┐     scrapes      ┌──────────────────┐    │
│  │  Spring Boot App  │ ─/actuator/─────▶│   Prometheus     │    │
│  │   port 8080       │  prometheus      │   port 9090      │    │
│  │                   │                 └────────┬─────────┘    │
│  │  ┌─────────────┐  │                          │ queries      │
│  │  │   MySQL DB   │  │                 ┌────────▼─────────┐    │
│  │  │  port 3306   │  │                 │     Grafana      │    │
│  │  └─────────────┘  │                 │   port 3000      │    │
│  └──────────────────┘                  └──────────────────┘    │
└─────────────────────────────────────────────────────────────────┘

Kubernetes:
  [Pod] ──startupProbe──▶ wait until app starts
       ──livenessProbe──▶ restart if broken
       ──readinessProbe─▶ remove from load-balancer if not ready
```

---

## Quick Start

```bash
# Option A — Run app only (MySQL must be running locally)
mvn clean package -DskipTests
mvn spring-boot:run

# Option B — Full stack: App + MySQL + Prometheus + Grafana
mvn clean package -DskipTests
docker compose up --build
```

**Service URLs after startup:**

| Service | URL | Credentials |
|---|---|---|
| Spring Boot App | http://localhost:8080 | — |
| H2 Console (tests only) | http://localhost:8080/h2-console | sa / (blank) |
| Prometheus | http://localhost:9090 | — |
| Grafana | http://localhost:3000 | admin / admin |
| MySQL | localhost:3306 | root / root |

---

## Topic 1: Monitoring Tools

### Spring Boot Actuator

Add one dependency to get dozens of operational endpoints automatically:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

**Key endpoints:**

| Endpoint | What it shows |
|---|---|
| `GET /actuator/health` | Overall health rollup of all indicators |
| `GET /actuator/metrics` | Full list of registered metric names |
| `GET /actuator/prometheus` | All metrics in Prometheus text format |
| `GET /actuator/info` | App info (name, version, Java version) |
| `GET /actuator/env` | All environment properties |
| `GET /actuator/loggers` | Logger levels — changeable at runtime |
| `GET /actuator/threaddump` | JVM thread dump |
| `GET /actuator/beans` | All Spring beans in context |
| `GET /demo/actuator-guide` | Quick-reference JSON for this demo |

> All endpoints are configured in `application.yml` under `management.endpoints.web.exposure.include`

---

### Micrometer — Metrics Abstraction Layer

Micrometer is to metrics what SLF4J is to logging — write once, export anywhere.

```
Your Code  ──▶  Micrometer API  ──▶  Registry  ──▶  Prometheus
                                                 ──▶  Datadog
                                                 ──▶  CloudWatch
                                                 ──▶  Graphite
```

Add the Prometheus registry:

```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-registry-prometheus</artifactId>
</dependency>
```

---

### Three Metric Types

#### 1. Counter — Monotonically Increasing Count

Tracks how many times something happened. Never goes down.

```java
Counter ordersCreatedCounter = Counter.builder("orders.created.total")
        .description("Total number of orders created")
        .tag("app", "monitoring-demo")
        .register(meterRegistry);

ordersCreatedCounter.increment();
```

**Prometheus queries:**
```promql
orders_created_total                        # raw count
rate(orders_created_total[5m])              # creation rate per second over 5 min
increase(orders_failed_total[1h])           # total failures in last hour
```

#### 2. Timer — Measures Duration + Throughput

Records how long something took and how often it ran. Generates count, sum, and histogram buckets automatically.

```java
Timer orderProcessingTimer = Timer.builder("orders.processing.duration")
        .description("Time taken to process an order")
        .register(meterRegistry);

orderProcessingTimer.record(() -> {
    // ... processing logic (50–300 ms random delay in this demo)
});
```

**Prometheus queries:**
```promql
histogram_quantile(0.95, orders_processing_duration_seconds_bucket)  # 95th percentile
histogram_quantile(0.50, orders_processing_duration_seconds_bucket)  # median
rate(orders_processing_duration_seconds_count[5m])                   # throughput
```

#### 3. Gauge — Current Value Snapshot

Point-in-time reading. Can go up or down. Backed by a live source.

```java
// DB-backed gauge — re-queries MySQL on every Prometheus scrape
Gauge.builder("orders.pending.count", orderRepository,
              repo -> repo.countByStatus(PENDING))
     .register(meterRegistry);

// In-memory gauge backed by an AtomicInteger
Gauge.builder("orders.active.count", activeOrdersGauge, AtomicInteger::get)
     .register(meterRegistry);
```

**Prometheus queries:**
```promql
orders_pending_count       # current pending orders in DB
orders_active_count        # currently processing (in memory)
```

#### `@Timed` — One-Line Timer on a Controller

```java
@PostMapping
@Timed(value = "api.orders.create", description = "Time to create an order")
public ResponseEntity<Order> createOrder(@RequestBody Map<String, Object> body) { ... }
```

---

### Auto-Generated Metrics (Zero Code)

| Metric | What it tracks |
|---|---|
| `http.server.requests` | Every HTTP request — method, URI, status, duration |
| `jvm.memory.used` | JVM heap and non-heap memory |
| `jvm.gc.pause` | Garbage collection pause durations |
| `hikaricp.connections` | MySQL connection pool (active, idle, pending, max) |
| `hikaricp.connections.acquire` | Time waiting to acquire a DB connection |
| `process.cpu.usage` | CPU usage of the JVM process |
| `jdbc.connections.active` | Active JDBC connections |

---

### Grafana Dashboard IDs

| Dashboard ID | Name | Best for |
|---|---|---|
| `4701` | JVM Micrometer | JVM memory, GC, threads |
| `11378` | Spring Boot 3.x Statistics | HTTP requests, HikariCP |
| `7362` | MySQL Overview | Database metrics |

---

## Topic 2: Health Checks

### Three Layers of Health Checks

```
Layer 1: Built-in           (auto-detected by Spring Boot)
Layer 2: Custom Indicators  (implement HealthIndicator)
Layer 3: K8s Probes         (liveness / readiness / startup)
```

### Layer 1: Built-in Health Indicators

| Indicator | Checks |
|---|---|
| `db` | Can Spring execute a test query against MySQL? |
| `ping` | Always UP — used as a simple heartbeat |
| `diskSpace` | Is there enough free disk space? |

### Layer 2: Custom Health Indicators

Implement `HealthIndicator`, return `Health.up()` / `Health.down()` / `Health.unknown()`.

**`DatabaseHealthIndicator.java`** — Queries MySQL and applies a business rule: if `failedOrders > 100` → DOWN.

```java
@Component("database")
public class DatabaseHealthIndicator implements HealthIndicator {
    public Health health() {
        long failedOrders = orderRepository.countByStatus(FAILED);
        if (failedOrders > 100) {
            return Health.down()
                    .withDetail("reason", "Too many failed orders: " + failedOrders)
                    .build();
        }
        return Health.up()
                .withDetail("totalOrders", orderRepository.count())
                .withDetail("failedOrders", failedOrders)
                .build();
    }
}
```

**`ExternalApiHealthIndicator.java`** — Pings `httpbin.org` with a 3-second timeout. DOWN if connection fails or HTTP status != 200.

**`DiskSpaceHealthIndicator.java`** — Custom thresholds:

```
Free Space > 500 MB  → UP      (Health.up)
100 MB – 500 MB      → UNKNOWN (Health.unknown — shown as WARNING)
< 100 MB             → DOWN    (Health.down)
```

### Health Response Status Codes

| Status | HTTP Code | Meaning | K8s Action |
|---|---|---|---|
| `UP` | 200 | Healthy | Normal |
| `DOWN` | 503 | Unhealthy | Depends on probe type |
| `OUT_OF_SERVICE` | 503 | Intentionally offline | Depends on probe type |
| `UNKNOWN` | 200 | Cannot determine | None |

### Layer 3: Kubernetes Liveness & Readiness Probes

| Probe | Endpoint | Kubernetes action on failure |
|---|---|---|
| **Startup** | `/actuator/health/liveness` | Wait — prevents premature liveness kills during startup |
| **Liveness** | `/actuator/health/liveness` | **RESTART** the pod |
| **Readiness** | `/actuator/health/readiness` | **REMOVE** pod from load-balancer |

Enable in `application.yml`:
```yaml
management:
  health:
    livenessstate:
      enabled: true
    readinessstate:
      enabled: true
```

**Trigger state changes via `LivenessReadinessProbe.java`:**

```bash
# Check current state
curl http://localhost:8080/demo/health/state

# Remove from load-balancer (readiness DOWN)
curl -X POST http://localhost:8080/demo/health/refuse
curl http://localhost:8080/actuator/health/readiness   # → 503

# Restore readiness
curl -X POST http://localhost:8080/demo/health/accept

# Simulate unrecoverable error (triggers K8s restart)
curl -X POST http://localhost:8080/demo/health/break
curl http://localhost:8080/actuator/health/liveness    # → 503
```

---

## Topic 3: Deployment

### Step 1: Build the JAR

```bash
cd monitoring-demo
mvn clean package -DskipTests
# Output: target/monitoring-demo-1.0.0.jar

java -jar target/monitoring-demo-1.0.0.jar
```

### Step 2: Build Docker Image (Multi-stage)

```bash
docker build -t monitoring-demo:1.0.0 .
docker run -p 8080:8080 monitoring-demo:1.0.0
```

**Multi-stage build layout:**

```
Stage 1 (builder) — eclipse-temurin:17-jdk-alpine
  ├── Download Maven dependencies (cached layer)
  └── Compile + package → monitoring-demo-1.0.0.jar

Stage 2 (runtime) — eclipse-temurin:17-jre-alpine
  ├── No JDK — smaller image, smaller attack surface
  ├── Non-root user (spring:spring)
  └── Copy only the JAR from Stage 1
```

**Key JVM flags:**
```dockerfile
ENV JAVA_OPTS="-XX:+UseContainerSupport \
               -XX:MaxRAMPercentage=75.0 \
               -Djava.security.egd=file:/dev/./urandom"
```

### Step 3: Docker Compose (Full Stack)

```bash
docker compose up --build     # Start: MySQL + App + Prometheus + Grafana
docker compose ps             # Check container status
docker compose logs app       # App logs
docker compose down -v        # Stop and remove all volumes
```

**Service startup order:**
```
MySQL (health check: mysqladmin ping)
  └── App (waits for MySQL healthy)
        └── Prometheus (scrapes /actuator/prometheus every 15s)
              └── Grafana (queries Prometheus)
```

### Step 4: Deploy to Kubernetes

```bash
kubectl apply -f k8s/

kubectl get pods
kubectl get deployments
kubectl describe pod <pod-name>
kubectl logs -f deployment/monitoring-demo
```

**K8s manifest files:**

| File | Purpose |
|---|---|
| `deployment.yml` | Pods, resource limits, all 3 probes, rolling update strategy |
| `service.yml` | ClusterIP — load balances across pods |
| `configmap.yml` | Externalised config (profile, actuator settings) |
| `hpa.yml` | Auto-scale 2→10 replicas on CPU >70% or memory >80% |

**Probe configuration in `deployment.yml`:**

```yaml
startupProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  failureThreshold: 12
  periodSeconds: 5

livenessProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  initialDelaySeconds: 30
  periodSeconds: 15
  failureThreshold: 3

readinessProbe:
  httpGet: { path: /actuator/health/readiness, port: 8080 }
  initialDelaySeconds: 15
  periodSeconds: 10
  failureThreshold: 3
```

**Rolling update (zero downtime):**

```bash
kubectl set image deployment/monitoring-demo \
  monitoring-demo=monitoring-demo:2.0.0

kubectl rollout status deployment/monitoring-demo
kubectl rollout undo deployment/monitoring-demo   # rollback
```

```yaml
strategy:
  rollingUpdate:
    maxSurge: 1        # Add 1 new pod before removing old one
    maxUnavailable: 0  # Never go below desired replica count
```

```bash
# Port-forward to test from local
kubectl port-forward svc/monitoring-demo-svc 8080:80
```

> **Production note:** MySQL credentials should be in a Kubernetes Secret, not a ConfigMap. Reference with `valueFrom.secretKeyRef` in `deployment.yml`.

---

## Topic 4: Distributed Tracing

### The Three Identifiers

| ID | Set by | Scope | Purpose |
|---|---|---|---|
| `traceId` | Micrometer/Brave (automatic) | Same across ALL services | Identifies the full request chain |
| `spanId` | Micrometer/Brave (automatic) | Unique per service hop | Identifies one unit of work |
| `correlationId` | YOU — `X-Correlation-ID` header | Same across ALL services | Your business-level identifier |

### How It Works

```
Client
  └─▶ monitoring-demo :8080     traceId=abc  spanId=111  correlationId=COR-XYZ
        └─▶ inventory-service :8082  traceId=abc  spanId=222  correlationId=COR-XYZ
```

**B3 header propagation (zero code):**

```java
@Bean
public RestTemplate restTemplate(RestTemplateBuilder builder) {
    return builder.build();
    // Brave auto-adds: X-B3-TraceId, X-B3-SpanId, X-B3-ParentSpanId
}
```

**Logging pattern in `application.yml`:**

```yaml
logging:
  pattern:
    level: "%5p [${spring.application.name},%X{traceId:-},%X{spanId:-},%X{correlationId:-}]"
```

Every log line now looks like:
```
INFO [monitoring-demo,  6f8a2b1c4d5e9f0a, 1a2b3c4d, COR-A1B2C3D4] - Created order #1
INFO [inventory-service,6f8a2b1c4d5e9f0a, 5e6f7a8b, COR-A1B2C3D4] - Inventory lookup
```

**Demo commands:**

```bash
# Single request — shows both services' IDs side by side
curl http://localhost:8080/demo/tracing/trace | python -m json.tool

# Provide your own correlation ID
curl -H "X-Correlation-ID: TICKET-42" http://localhost:8080/demo/tracing/trace
```

**Zipkin UI (http://localhost:9411):** Run Query → click a trace → see the waterfall with both spans, duration, HTTP method, and URL per span. Search directly by `traceId` from the response JSON.

---

## Troubleshooting

| Problem | Fix |
|---|---|
| `Unknown database 'ordersdb'` | JDBC URL needs `createDatabaseIfNotExist=true` — already in `application.yml` |
| App starts before MySQL is ready | `depends_on: condition: service_healthy` in `docker-compose.yml` handles this |
| `/actuator/prometheus` returns 404 | Add `prometheus` to `management.endpoints.web.exposure.include` |
| Health shows DOWN for externalApi | `httpbin.org` is unreachable — check internet connectivity |
| K8s pod crashlooping | `kubectl describe pod <name>` — check probe failure events |
| Metrics not showing in Grafana | Check Prometheus Targets page — app must be UP and scrape interval must have elapsed |

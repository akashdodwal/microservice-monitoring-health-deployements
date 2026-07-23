# Spring Boot: Monitoring, Health Checks & Deployment
## Presentation Guide & Demo Walkthrough

---

## Architecture Overview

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

# Import Postman collection for demo
# File: monitoring-demo.postman_collection.json
```

**URLs after startup:**
| Service | URL | Credentials |
|---|---|---|
| Spring Boot App | http://localhost:8080 | — |
| H2 Console (tests only) | http://localhost:8080/h2-console | sa / (blank) |
| Prometheus | http://localhost:9090 | — |
| Grafana | http://localhost:3000 | admin / admin |
| MySQL | localhost:3306 | root / root |

---

## TOPIC 1: Monitoring Tools

### What is Spring Boot Actuator?

Spring Boot Actuator adds production-ready endpoints automatically.
Add one dependency — get dozens of operational endpoints for free.

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

### Key Actuator Endpoints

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

### Micrometer — The Metrics Abstraction Layer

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

### Three Metric Types — `OrderMetricsService.java`

#### 1. Counter — Monotonically Increasing Count

Tracks how many times something happened. Never goes down.

```java
// Registration (once, in constructor)
Counter ordersCreatedCounter = Counter.builder("orders.created.total")
        .description("Total number of orders created")
        .tag("app", "monitoring-demo")
        .register(meterRegistry);

// Usage (called on each event)
ordersCreatedCounter.increment();
```

**In this demo:** tracks `orders.created.total`, `orders.completed.total`, `orders.failed.total`

**Prometheus queries:**
```promql
orders_created_total                        # raw count
rate(orders_created_total[5m])              # creation rate per second over 5 min
increase(orders_failed_total[1h])           # total failures in last hour
```

---

#### 2. Timer — Measures Duration + Throughput

Records how long something took and how often it ran. Generates count, sum, and histogram buckets automatically.

```java
// Registration
Timer orderProcessingTimer = Timer.builder("orders.processing.duration")
        .description("Time taken to process an order")
        .register(meterRegistry);

// Usage — wraps the timed block
orderProcessingTimer.record(() -> {
    // ... processing logic (50–300 ms random delay in this demo)
});
```

**In this demo:** `OrderService.processOrder()` wraps its logic in the timer.
The 10% random failure rate means you'll see failed orders appear in metrics too.

**Prometheus queries:**
```promql
histogram_quantile(0.95, orders_processing_duration_seconds_bucket)  # 95th percentile
histogram_quantile(0.50, orders_processing_duration_seconds_bucket)  # median
rate(orders_processing_duration_seconds_count[5m])                   # throughput
```

---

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

**In this demo:** two gauges — `orders.pending.count` (queries MySQL) and `orders.active.count` (in-memory, tracks orders currently being processed).

**Prometheus queries:**
```promql
orders_pending_count       # current pending orders in DB
orders_active_count        # currently processing (in memory)
```

---

### `@Timed` — One-Line Timer on a Controller

No MeterRegistry wiring needed — just annotate:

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

> `hikaricp.*` metrics are especially useful with MySQL — visible in Grafana once you have traffic.

---

### Prometheus + Grafana Setup

```bash
# After docker-compose up:
# 1. Open Prometheus: http://localhost:9090
#    Status → Targets → monitoring-demo should be UP
#    Try: orders_created_total

# 2. Open Grafana: http://localhost:3000 (admin/admin)
#    Dashboards → Import → use ID from grafana.com:
```

| Dashboard ID | Name | Best for |
|---|---|---|
| `4701` | JVM Micrometer | JVM memory, GC, threads |
| `11378` | Spring Boot 3.x Statistics | HTTP requests, HikariCP |
| `7362` | MySQL Overview | Database metrics |

---

## TOPIC 2: Health Checks

### Three Layers of Health Checks

```
Layer 1: Built-in           (auto-detected by Spring Boot)
Layer 2: Custom Indicators  (implement HealthIndicator)
Layer 3: K8s Probes         (liveness / readiness / startup)
```

---

### Layer 1: Built-in Health Indicators

Spring Boot auto-wires these when the dependencies are on the classpath:

| Indicator | Checks |
|---|---|
| `db` | Can Spring execute a test query against MySQL? |
| `ping` | Always UP — used as a simple heartbeat |
| `diskSpace` | Is there enough free disk space? |

```bash
curl http://localhost:8080/actuator/health | python -m json.tool
```

---

### Layer 2: Custom Health Indicators

Implement `HealthIndicator`, return `Health.up()` / `Health.down()` / `Health.unknown()`.

#### `DatabaseHealthIndicator.java`
Queries MySQL and applies a **business rule**: if `failedOrders > 100` → DOWN.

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

```bash
curl http://localhost:8080/actuator/health/database
```

---

#### `ExternalApiHealthIndicator.java`
Pings `httpbin.org` with a 3-second timeout. In real projects this would be your payment gateway, auth service, message broker, etc.

```java
@Component("externalApi")
public class ExternalApiHealthIndicator implements HealthIndicator {
    public Health health() {
        // Connects to https://httpbin.org/status/200
        // Returns response time in details
        // DOWN if connection fails or HTTP status != 200
    }
}
```

```bash
curl http://localhost:8080/actuator/health/externalApi
```

---

#### `DiskSpaceHealthIndicator.java`
Custom thresholds beyond Spring's built-in check — shows `WARNING` state using `Health.unknown()`.

```
Free Space > 500 MB  → UP      (Health.up)
100 MB – 500 MB      → UNKNOWN (Health.unknown — shown as WARNING)
< 100 MB             → DOWN    (Health.down)
```

```bash
curl http://localhost:8080/actuator/health/diskSpace
```

---

### Health Response Status Codes

| Status | HTTP Code | Meaning | K8s Action |
|---|---|---|---|
| `UP` | 200 | Healthy | Normal |
| `DOWN` | 503 | Unhealthy | Depends on probe type |
| `OUT_OF_SERVICE` | 503 | Intentionally offline | Depends on probe type |
| `UNKNOWN` | 200 | Cannot determine | None |

---

### Layer 3: Kubernetes Liveness & Readiness Probes

Spring Boot exposes two special health endpoints for Kubernetes:

| Probe | Endpoint | Kubernetes action on failure |
|---|---|---|
| **Startup** | `/actuator/health/liveness` | Wait — prevents premature liveness kills during startup |
| **Liveness** | `/actuator/health/liveness` | **RESTART** the pod |
| **Readiness** | `/actuator/health/readiness` | **REMOVE** pod from load-balancer (stop sending traffic) |

Enable in `application.yml`:
```yaml
management:
  health:
    livenessstate:
      enabled: true
    readinessstate:
      enabled: true
```

#### How `LivenessReadinessProbe.java` Works

Uses Spring's `AvailabilityChangeEvent` — publishes state changes to the application context:

```java
// Remove pod from load-balancer (k8s stops routing here)
AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.REFUSING_TRAFFIC);

// Add pod back to load-balancer
AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.ACCEPTING_TRAFFIC);

// Signal unrecoverable error (k8s will restart the pod)
AvailabilityChangeEvent.publish(eventPublisher, this, LivenessState.BROKEN);
```

#### Demo — Trigger State Changes

```bash
# Step 1: Check current state
curl http://localhost:8080/demo/health/state

# Step 2: Remove from load-balancer (readiness DOWN)
curl -X POST http://localhost:8080/demo/health/refuse

# Verify — readiness is now REFUSING_TRAFFIC (503)
curl http://localhost:8080/actuator/health/readiness

# Step 3: Add back to load-balancer
curl -X POST http://localhost:8080/demo/health/accept

# Step 4: Simulate unrecoverable error (liveness BROKEN → k8s restart)
curl -X POST http://localhost:8080/demo/health/break

# Verify — liveness is now BROKEN (503)
curl http://localhost:8080/actuator/health/liveness
```

---

## TOPIC 3: Deployment Steps

### Step 1: Build the JAR

```bash
cd monitoring-demo
mvn clean package -DskipTests
# Output: target/monitoring-demo-1.0.0.jar

# Run the JAR directly
java -jar target/monitoring-demo-1.0.0.jar
```

---

### Step 2: Build Docker Image (Multi-stage)

```bash
docker build -t monitoring-demo:1.0.0 .
docker run -p 8080:8080 monitoring-demo:1.0.0
```

**Why multi-stage?** The `Dockerfile` uses two FROM statements:

```
Stage 1 (builder) — eclipse-temurin:17-jdk-alpine
  ├── Download Maven dependencies (cached layer)
  └── Compile + package → monitoring-demo-1.0.0.jar

Stage 2 (runtime) — eclipse-temurin:17-jre-alpine
  ├── No JDK — smaller image, smaller attack surface
  ├── Non-root user (spring:spring)
  └── Copy only the JAR from Stage 1
```

**Key JVM flags baked in:**
```dockerfile
ENV JAVA_OPTS="-XX:+UseContainerSupport \   # Respect Docker memory limits
               -XX:MaxRAMPercentage=75.0 \  # Use max 75% of container RAM for heap
               -Djava.security.egd=file:/dev/./urandom"  # Faster startup
```

---

### Step 3: Run Full Stack with Docker Compose

```bash
docker compose up --build     # Start: MySQL + App + Prometheus + Grafana
docker compose ps             # Check container status
docker compose logs app       # App logs
docker compose logs mysql     # MySQL logs
docker compose down -v        # Stop and remove all volumes
```

**Service startup order:**
```
MySQL (health check: mysqladmin ping)
  └── App (waits for MySQL healthy)
        └── Prometheus (scrapes /actuator/prometheus every 15s)
              └── Grafana (queries Prometheus)
```

**MySQL connection inside Docker Compose:**
The app uses `SPRING_DATASOURCE_URL=jdbc:mysql://mysql:3306/ordersdb` — `mysql` is the Docker Compose service name, not `localhost`.

---

### Step 4: Deploy to Kubernetes

#### Apply All Manifests

```bash
kubectl apply -f k8s/

kubectl get pods                              # Watch pod status
kubectl get deployments                       # Deployment status
kubectl describe pod <pod-name>               # Probe events, errors
kubectl logs -f deployment/monitoring-demo    # App logs
```

#### K8s Files at a Glance

| File | Purpose |
|---|---|
| `deployment.yml` | Pods, resource limits, all 3 probes, rolling update strategy |
| `service.yml` | ClusterIP — load balances across pods |
| `configmap.yml` | Externalised config (profile, actuator settings) |
| `hpa.yml` | Auto-scale 2→10 replicas on CPU >70% or memory >80% |

#### All Three Probes in `deployment.yml`

```yaml
# Startup — disables liveness/readiness during startup (max 60s = 12 × 5s)
startupProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  failureThreshold: 12
  periodSeconds: 5

# Liveness — restart pod if this fails 3 times
livenessProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  initialDelaySeconds: 30
  periodSeconds: 15
  failureThreshold: 3

# Readiness — remove from load-balancer if this fails 3 times
readinessProbe:
  httpGet: { path: /actuator/health/readiness, port: 8080 }
  initialDelaySeconds: 15
  periodSeconds: 10
  failureThreshold: 3
```

#### Rolling Update (Zero Downtime)

```bash
# Deploy new version — replaces pods one at a time
kubectl set image deployment/monitoring-demo \
  monitoring-demo=monitoring-demo:2.0.0

# Watch the rollout
kubectl rollout status deployment/monitoring-demo

# Rollback if something goes wrong
kubectl rollout undo deployment/monitoring-demo
```

**Why zero downtime?** The strategy in `deployment.yml`:
```yaml
strategy:
  rollingUpdate:
    maxSurge: 1        # Add 1 new pod before removing old one
    maxUnavailable: 0  # Never go below desired replica count
```

#### Port-Forward to Test from Local

```bash
kubectl port-forward svc/monitoring-demo-svc 8080:80
# Now http://localhost:8080 hits the k8s pod
```

> **Production note:** MySQL credentials should be in a Kubernetes Secret, not a ConfigMap.
> Reference with `valueFrom.secretKeyRef` in `deployment.yml`.

---

---

## TOPIC 4: Distributed Tracing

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

- `traceId` is the **same** — both services are part of one trace
- `spanId` is **different** — each service is a separate span within that trace
- `correlationId` is the **same** — your custom header flows end-to-end

### What Does The Work

**B3 header propagation (zero code):**
```java
// RestTemplateConfig.java — just declaring the bean is enough
@Bean
public RestTemplate restTemplate(RestTemplateBuilder builder) {
    return builder.build();
    // Brave auto-adds: X-B3-TraceId, X-B3-SpanId, X-B3-ParentSpanId
}
```

**Correlation ID filter (CorrelationIdFilter.java):**
```java
String correlationId = request.getHeader("X-Correlation-ID");
if (correlationId == null) {
    correlationId = "COR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
}
MDC.put("correlationId", correlationId);  // → appears in every log line
```

**Logging pattern (application.yml):**
```yaml
logging:
  pattern:
    level: "%5p [${spring.application.name},%X{traceId:-},%X{spanId:-},%X{correlationId:-}]"
```

**Every log line now looks like:**
```
INFO [monitoring-demo,  6f8a2b1c4d5e9f0a, 1a2b3c4d, COR-A1B2C3D4] - Created order #1
INFO [inventory-service,6f8a2b1c4d5e9f0a, 5e6f7a8b, COR-A1B2C3D4] - Inventory lookup
```

### Demo

```bash
# Single request — shows both services' IDs side by side
curl http://localhost:8080/demo/tracing/trace | python -m json.tool

# Provide your own correlation ID (e.g. a ticket number, user ID)
curl -H "X-Correlation-ID: TICKET-42" http://localhost:8080/demo/tracing/trace

# Open Zipkin to see the waterfall trace
# http://localhost:9411 → Run Query → click the trace → see both spans
```

### Zipkin UI (http://localhost:9411)

1. Open http://localhost:9411
2. Click **Run Query**
3. Click on a trace → see waterfall: `monitoring-demo` span → `inventory-service` span
4. Each span shows: service name, duration, HTTP method, URL
5. Search directly by `traceId` from the response JSON

---

## Complete Demo Script (Presentation Flow)

```bash
# ── SETUP ───────────────────────────────────────────────────────
mvn clean package -DskipTests
docker compose up --build    # or: mvn spring-boot:run

# ── TOPIC 1: MONITORING TOOLS ───────────────────────────────────

# 1a. Explore Actuator endpoints
curl http://localhost:8080/demo/actuator-guide | python -m json.tool

# 1b. Create orders to generate metrics
curl -s -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"product": "Laptop", "quantity": 1, "price": 999.99}'

curl -s -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"product": "Phone", "quantity": 2, "price": 499.99}'

curl -s -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"product": "Tablet", "quantity": 1, "price": 349.99}'

# 1c. Process orders (triggers Timer + 10% random failure rate)
curl -X POST http://localhost:8080/api/orders/1/process
curl -X POST http://localhost:8080/api/orders/2/process
curl -X POST http://localhost:8080/api/orders/3/process

# 1d. Inspect custom metrics
curl http://localhost:8080/actuator/metrics/orders.created.total
curl http://localhost:8080/actuator/metrics/orders.processing.duration
curl http://localhost:8080/actuator/metrics/orders.pending.count

# 1e. See all metrics in Prometheus format
curl http://localhost:8080/actuator/prometheus | grep orders

# 1f. Change log level at runtime — no restart needed!
curl -X POST http://localhost:8080/actuator/loggers/com.example.monitoring \
  -H "Content-Type: application/json" \
  -d '{"configuredLevel": "TRACE"}'

# ── TOPIC 2: HEALTH CHECKS ──────────────────────────────────────

# 2a. Full health rollup
curl http://localhost:8080/actuator/health | python -m json.tool

# 2b. Individual custom indicators
curl http://localhost:8080/actuator/health/database
curl http://localhost:8080/actuator/health/externalApi
curl http://localhost:8080/actuator/health/diskSpace

# 2c. Simulate K8s readiness failure
curl http://localhost:8080/demo/health/state
curl -X POST http://localhost:8080/demo/health/refuse
curl http://localhost:8080/actuator/health/readiness   # → 503

# 2d. Restore readiness
curl -X POST http://localhost:8080/demo/health/accept
curl http://localhost:8080/actuator/health/readiness   # → 200

# 2e. Simulate liveness failure (would trigger K8s restart)
curl -X POST http://localhost:8080/demo/health/break
curl http://localhost:8080/actuator/health/liveness    # → 503

# ── TOPIC 3: DEPLOYMENT ─────────────────────────────────────────

# 3a. Show Dockerfile multi-stage build
cat Dockerfile

# 3b. Build and inspect Docker image size
docker build -t monitoring-demo:1.0.0 .
docker images monitoring-demo

# 3c. Show docker-compose stack (MySQL + App + Prometheus + Grafana)
docker compose ps

# 3d. Show k8s manifests
cat k8s/deployment.yml    # focus on the three probe sections
kubectl apply -f k8s/
kubectl get pods
kubectl rollout status deployment/monitoring-demo
```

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

# =====================================================================
# TOPIC: DEPLOYMENT STEPS — Multi-stage Docker Build
# =====================================================================

# Stage 1: Build the JAR
FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /build

# Copy Maven wrapper and pom first (layer caching — only re-downloads deps when pom changes)
COPY pom.xml .
COPY .mvn/ .mvn/
COPY mvnw .

# Download dependencies (cached layer)
RUN ./mvnw dependency:go-offline -q

# Copy source and build
COPY src/ src/
RUN ./mvnw clean package -DskipTests -q

# Stage 2: Minimal runtime image (no JDK, only JRE)
FROM eclipse-temurin:17-jre-alpine AS runtime

WORKDIR /app

# Create non-root user for security best practice
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

# Copy the JAR from the builder stage
COPY --from=builder /build/target/*.jar app.jar

# Expose the application port
EXPOSE 8080

# ---- JVM tuning for containers ----
# -XX:+UseContainerSupport  → respect Docker memory limits (not host RAM)
# -XX:MaxRAMPercentage=75.0 → use max 75% of container memory for heap
# -Djava.security.egd      → faster startup by using /dev/urandom
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

# ---- Health check baked into image ----
# Docker / container orchestrators can use this to verify the app is healthy
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1

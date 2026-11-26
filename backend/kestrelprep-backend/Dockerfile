# ============================================================
# Stage 1 – dependency cache
# Pull Maven deps in a separate layer so they survive code changes.
# ============================================================
FROM maven:3.9-amazoncorretto-21 AS deps

WORKDIR /build

# Copy only the POM first so this layer is only invalidated when deps change.
COPY pom.xml .
RUN mvn dependency:go-offline -B -q

# ============================================================
# Stage 2 – compile & package
# ============================================================
FROM deps AS build

WORKDIR /build

COPY src ./src
# Skip tests here; tests run in CI, not in the image build.
RUN mvn package -B -q -DskipTests

# ============================================================
# Stage 3 – runtime (minimal JRE, no JDK, no Maven)
# ============================================================
FROM amazoncorretto:21-al2023-jre AS runtime

# Create a non-root user and group
RUN groupadd --system appgroup && useradd --system --gid appgroup --no-create-home appuser

WORKDIR /app

# Copy the fat jar produced by the build stage
COPY --from=build /build/target/*.jar app.jar

# Ownership: only the app user can read the jar
RUN chown appuser:appgroup app.jar

USER appuser

# ── JVM flags ────────────────────────────────────────────────────────────────
# -XX:MaxRAMPercentage=75     use up to 75 % of the container memory limit
# -XX:+UseContainerSupport   respect cgroup memory/CPU limits (on by default in JDK 8u191+)
# -XX:+ExitOnOutOfMemoryError crash fast on OOM so Docker can restart immediately
# -Djava.security.egd=...    faster SecureRandom on Linux (important for OTP generation)
# JAVA_OPTS can override or extend from docker-compose for profile-specific tuning.
ENV JAVA_OPTS="-XX:+UseContainerSupport \
               -XX:MaxRAMPercentage=75.0 \
               -XX:+ExitOnOutOfMemoryError \
               -Djava.security.egd=file:/dev/./urandom"

# SPRING_PROFILES_ACTIVE is set by docker-compose per service:
#   api    -> starts the Spring MVC web server (port 8080)
#   worker -> headless Kafka consumer, no web server, no Mongo
ENV SPRING_PROFILES_ACTIVE=api

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]

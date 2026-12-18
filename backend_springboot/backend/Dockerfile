# Backend image for hosting (Render, Fly, any Docker host).
# Build context is this folder:   docker build -t jackzilla-backend .
#
# All configuration comes from environment variables at runtime - nothing secret is baked in.
# See DEPLOYMENT.md at the repo root for the full list.

# ---- Build stage -------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Resolve dependencies first so this layer is cached until pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Tests run locally / in CI (they need no external services); skipping them keeps the host's build fast.
RUN mvn -B -q package -DskipTests

# ---- Runtime stage -----------------------------------------------------------------------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Don't run as root.
RUN useradd --system --create-home --uid 10001 app && mkdir -p /app/uploads && chown -R app:app /app
COPY --from=build --chown=app:app /build/target/*.jar /app/app.jar
USER app

# Tuned for a small machine (free tier: 512 MB RAM, a fraction of a CPU):
#  - SerialGC + C1-only JIT       -> lowest memory/CPU overhead, fastest warm-up on a slow CPU
#  - MaxRAMPercentage=65          -> leave room for metaspace, thread stacks and native memory
#  - ExitOnOutOfMemoryError       -> let the platform restart us rather than limp along
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=65 -Xss512k -XX:+ExitOnOutOfMemoryError"
ENV APP_UPLOAD_DIR=/app/uploads

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

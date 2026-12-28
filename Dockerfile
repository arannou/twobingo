# Backend image (TB-18): Spring Boot jar, run with a Java 25 JRE.
# Build: docker build -t twobingo-backend .   (or use docker compose, see docs/technical/deployment.md)

# 1. Build the jar
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
# download the dependencies first, so this layer is cached while only the code changes
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

# 2. Run the jar
FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S twobingo && adduser -S twobingo -G twobingo
COPY --from=build /app/target/twobingo-*.jar app.jar

# 3. Cloud Run image (TB-26): nginx in front, one port. Only built with "--target cloudrun"
FROM runtime AS cloudrun
RUN apk add --no-cache nginx
COPY deploy/cloudrun/nginx.conf deploy/cloudrun/start.sh /app/
USER twobingo
# heap size: the rest of the memory is for the threads, the sockets and nginx
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:TieredStopAtLevel=1"
EXPOSE 8080
ENTRYPOINT ["/app/start.sh"]

# 4. Default image, for docker compose
FROM runtime AS backend
USER twobingo
# 8081: REST API, 9092: Socket.io
EXPOSE 8081 9092
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=5 \
  CMD wget -q -O /dev/null http://localhost:8081/api/twobingo/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

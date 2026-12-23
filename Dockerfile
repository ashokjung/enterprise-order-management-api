# syntax=docker/dockerfile:1
# The build stage always runs on the builder's own CPU type, so multi-platform images do not compile under emulation.
FROM --platform=$BUILDPLATFORM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
# Tests already ran in the CI job that this image build depends on.
RUN mvn -B -ntp -DskipTests package \
  && java -Djarmode=tools -jar target/app.jar extract --layers --destination /layers

FROM eclipse-temurin:25-jre-alpine AS runtime
RUN apk upgrade --no-cache && addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
WORKDIR /app
# Ordered from rarely to often changed, so a normal release only replaces the small last layer.
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
USER 10001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]

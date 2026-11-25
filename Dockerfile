# syntax=docker/dockerfile:1

FROM maven:3.9.16-eclipse-temurin-21-noble AS compilacion
WORKDIR /compilacion
COPY pom.xml ./
COPY src/main/ ./src/main/
COPY db/migration/ ./db/migration/
RUN --mount=type=cache,target=/root/.m2 \
    mvn --batch-mode --no-transfer-progress -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
COPY --from=compilacion /compilacion/target/myhome-sjl-*.jar /app/myhome.jar
ENV MYHOME_DIRECCION=0.0.0.0 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=40.0"
USER 10001:1000
EXPOSE 10000
CMD ["/bin/sh", "-c", "exec java -jar /app/myhome.jar --server.port=\"${PORT:-${MYHOME_PUERTO:-10000}}\""]

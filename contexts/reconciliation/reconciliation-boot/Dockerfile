# Built from the boot jar: ./gradlew :contexts:reconciliation:reconciliation-boot:bootJar
FROM eclipse-temurin:25-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 recon

WORKDIR /app
COPY build/libs/reconciliation.jar reconciliation.jar
USER recon

EXPOSE 8004
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/reconciliation.jar"]

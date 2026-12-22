# Multi-stage build using root context
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY backend/pom.xml /app/backend/pom.xml
COPY backend/src /app/backend/src
WORKDIR /app/backend
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /app/backend/target/*.jar /app/app.jar
RUN mkdir -p /app/data && chown -R app:app /app
USER app
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]

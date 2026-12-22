# O JRE basta para a API. docker-compose.judge-local.yml troca por um JDK, que o judge local exige.
ARG RUNTIME_IMAGE=eclipse-temurin:17-jre

FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM ${RUNTIME_IMAGE}
WORKDIR /app
ENV SPRING_PROFILES_ACTIVE=prod
COPY --from=build /workspace/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

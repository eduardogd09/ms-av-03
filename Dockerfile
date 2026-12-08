FROM maven:3.9.11-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /project
COPY . .
RUN mvn -B -pl "${MODULE}" -am verify && cp "${MODULE}/target/${MODULE}-1.0.0-SNAPSHOT.jar" /app.jar

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

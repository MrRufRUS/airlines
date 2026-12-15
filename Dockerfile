# Этап 1: сборка
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY . .
RUN ./gradlew bootJar --no-daemon

# Этап 2: запуск — только JRE и готовый jar
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /src/build/libs/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

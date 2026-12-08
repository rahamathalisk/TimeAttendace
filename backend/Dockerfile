# Build: docker build -t attendance-backend backend
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home app
WORKDIR /app
COPY --from=build /src/target/attendance-backend-1.0.0.jar app.jar
USER app
EXPOSE 8080
# DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET, CORS_ALLOWED_ORIGINS and AUTH_COOKIE_SECURE come from the environment.
ENTRYPOINT ["java", "-jar", "app.jar"]

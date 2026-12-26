# Build the Spring Boot application with the project's Java version.
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml .
COPY src ./src

# GitHub Actions runs the full test suite before Render deploys this commit.
# Skip executing tests again during the image build.
RUN mvn -B -ntp -DskipTests clean package


# Keep the runtime image smaller than the Maven build image.
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build --chown=10001:10001 /workspace/target/portfolio-*.jar /app/app.jar

# Run the application as a non-root user.
USER 10001:10001

# Render's default web-service port. Spring Boot reads Render's PORT env var.
EXPOSE 10000

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Dserver.address=0.0.0.0", "-jar", "/app/app.jar"]

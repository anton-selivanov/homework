# Homework Backend - Multi-stage Dockerfile
# Stage 1: Build
FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /app

# Copy pom.xml and download dependencies (layer caching)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source and build
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Runtime
FROM eclipse-temurin:25-jre-alpine

WORKDIR /app

# Install curl for health checks
RUN apk add --no-cache curl

# Create non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Copy built JAR
COPY --from=build /app/target/backend-1.0.0.jar app.jar

# Create uploads + seeder-package data directories with proper permissions
# (data/seed-packages/public and data/seed-packages/private are the SeedPackagesStore
# folders, created relative to the app CWD)
RUN mkdir -p /app/uploads/media /app/uploads/images /app/data/seed-packages/public /app/data/seed-packages/private && chown -R appuser:appgroup /app/uploads /app/data

EXPOSE 8080

# Run as non-root user
USER appuser

# Set environment variables for external configuration
ENV SPRING_JACKSON_TIMEZONE=UTC
ENV SERVER_PORT=8080

# Use exec form with environment variable expansion
ENTRYPOINT ["java", \
    "-Xms256m", \
    "-Xmx1g", \
    "-Dspring.jackson.time-zone=${SPRING_JACKSON_TIMEZONE}", \
    "-Dserver.port=${SERVER_PORT}", \
    "-jar", "app.jar"]

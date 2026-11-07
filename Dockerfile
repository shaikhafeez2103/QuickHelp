# Multi-stage Dockerfile for Quick Help (Java 22 + Spring Boot 3.3.4)
FROM eclipse-temurin:22-jdk-alpine AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN apk add --no-cache maven && mvn clean package -DskipTests

FROM eclipse-temurin:22-jre-alpine
WORKDIR /app
RUN mkdir -p /app/uploads/public /app/uploads/private
COPY --from=builder /app/target/quick-help-1.0.0.jar app.jar
EXPOSE 8080
ENV PORT=8080
ENV SPRING_PROFILES_ACTIVE=h2
ENTRYPOINT ["java", "-jar", "app.jar"]

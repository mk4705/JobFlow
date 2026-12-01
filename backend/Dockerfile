# ==============================================================================
# Stage 1: Build Spring Boot JAR using Maven Wrapper and JDK 21
# ==============================================================================
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /workspace

# Copy Maven wrapper and pom.xml first to cache dependency downloads
RUN apk add --no-cache curl unzip
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw .mvn/wrapper/maven-wrapper.properties \
    && chmod +x mvnw \
    && ./mvnw -B dependency:go-offline

# Copy application source and package the executable JAR
COPY src src
RUN ./mvnw -B clean package -DskipTests

# ==============================================================================
# Stage 2: Lightweight Java 21 JRE runtime (shared by api and worker profiles)
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN apk add --no-cache wget \
    && addgroup -S jobflow \
    && adduser -S jobflow -G jobflow

WORKDIR /app

COPY --from=builder /workspace/target/jobflow-backend-*.jar /app/app.jar
RUN chown -R jobflow:jobflow /app

USER jobflow:jobflow

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# Stage 1: Build executable JAR using Temurin JDK 21 (Alpine)
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

# Gradle 래퍼와 빌드 스크립트를 먼저 복사해 의존성 레이어 캐시 활용
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x ./gradlew && ./gradlew dependencies --no-daemon || true

COPY src ./src
RUN ./gradlew bootJar --no-daemon -x test \
    && cp "$(ls build/libs/*.jar | grep -v plain | head -n 1)" build/libs/app.jar

# Stage 2: Minimal JRE 21 runtime running as non-root user
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# 보안을 위해 root 대신 전용 비권한 사용자(appuser) 생성
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=builder --chown=appuser:appgroup /workspace/build/libs/app.jar /app/app.jar

USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]

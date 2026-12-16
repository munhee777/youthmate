# 화면·jar 빌드는 CPU 종류와 무관하므로 빌드하는 쪽 CPU로 돌려 다른 CPU용 이미지도 빠르게 만든다
FROM --platform=$BUILDPLATFORM node:24-slim AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend ./
RUN npm run build

FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
# 의존성 레이어를 먼저 받아 소스만 바뀐 빌드에서 재사용한다
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src src
COPY --from=frontend /frontend/dist src/main/resources/static
RUN ./gradlew --no-daemon bootJar -x test \
    && cp "$(ls build/libs/*.jar | grep -v plain)" app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home youthmate
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER youthmate
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]

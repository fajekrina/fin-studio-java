# syntax=docker/dockerfile:1
# Dibangun di GitLab CI (Kaniko) atau dengan `docker build` lokal. Membutuhkan gradlew + gradle/wrapper/gradle-wrapper.jar.
ARG JAVA_VERSION=21

FROM eclipse-temurin:${JAVA_VERSION}-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test \
 && java -Djarmode=tools -jar build/libs/fin-studio-service.jar extract --layers --launcher --destination build/extracted

FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime
ARG UID=2000
ARG GID=2000
RUN groupadd --gid ${GID} app \
 && useradd --uid ${UID} --gid ${GID} --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build /workspace/build/extracted/dependencies/ ./
COPY --from=build /workspace/build/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/build/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/build/extracted/application/ ./
ENV TZ=UTC \
    JAVA_TOOL_OPTIONS="-Duser.timezone=UTC -XX:MaxRAMPercentage=75"
USER app
EXPOSE 8000 8081
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]

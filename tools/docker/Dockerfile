# JAR_STAGE=builder builds the jar with Gradle inside Docker; JAR_STAGE=prebuilt (CI) takes
# modules/<MODULE>/build/libs/app.jar built on the host.
ARG JAR_STAGE=builder

# ---------- Build stage ----------
FROM --platform=$BUILDPLATFORM eclipse-temurin:25.0.5.1_2-jdk@sha256:eb239215d8ac266fa3bee3a79b24274dcfb53ce7e762d24d2147685435b1aaec AS builder

ARG MODULE
ARG GRADLE_OPTS
ENV GRADLE_OPTS=${GRADLE_OPTS}
WORKDIR /app

COPY gradlew gradle.properties build.gradle lombok.config ./
COPY gradle ./gradle
COPY config ./config
COPY tools/docker/gradle/settings-${MODULE}.gradle settings.gradle
COPY modules/${MODULE} ./modules/${MODULE}
COPY shared ./shared

RUN ./gradlew modules:${MODULE}:bootJar --no-daemon --build-cache -x test

# ---------- Prebuilt jar stage ----------
FROM scratch AS prebuilt

ARG MODULE
COPY modules/${MODULE}/build/libs/app.jar /app/modules/${MODULE}/build/libs/app.jar

# ---------- Selected jar source ----------
FROM ${JAR_STAGE} AS jar

# ---------- Busybox stage ----------
FROM busybox:1.38.0@sha256:a46257e06c82ad85242d0d38077d0a52d9896389ca60a1a59d3463db586e5fa4 AS bb

# ---------- Runtime stage ----------
FROM eclipse-temurin:25.0.5.1_2-jre@sha256:9d77fb5aea608a432ba5d27f56955e785b8f7f2f646672f702d1c662d4de556c

ARG MODULE
ARG PORT
WORKDIR /app

COPY --from=bb /bin/busybox /bin/busybox

RUN groupadd --system app && useradd --system --gid app --uid 10001 app

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

# jar
COPY --from=jar /app/modules/${MODULE}/build/libs/app.jar /app/app.jar

USER 10001

EXPOSE ${PORT}

ENTRYPOINT ["java", "-jar", "app.jar"]

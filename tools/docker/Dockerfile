# JAR_STAGE=builder builds the jar with Gradle inside Docker; JAR_STAGE=prebuilt (CI) takes
# modules/<MODULE>/build/libs/app.jar built on the host.
ARG JAR_STAGE=builder

# ---------- Build stage ----------
FROM --platform=$BUILDPLATFORM eclipse-temurin:25.0.4_7-jdk@sha256:97014c4b396021f9ddb7d592a7dbedb0c4e4215c29e03dc01c393558aefb71c2 AS builder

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
FROM busybox:1.38.0@sha256:fd7dc98638c8e305f4dc34e979f1c0fdfdcaeb0fbf8fcff77ae834b6da3d7e6e AS bb

# ---------- Runtime stage ----------
FROM eclipse-temurin:25.0.4_7-jre@sha256:bb036ed6cfdc57e3da7c22634d15f1b840d2caf76183861c80e81ca4b5104abb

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

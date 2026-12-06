# Imagem única para os quatro serviços, escolhidos pelo build arg SERVICE:
#   docker build --build-arg SERVICE=video-service -t fiapx/video-service .
# O processor-service usa INSTALL_FFMPEG=true.

FROM maven:3.9.9-eclipse-temurin-21 AS build
ARG SERVICE
WORKDIR /build
COPY . .
# O repositório Maven fica num cache do BuildKit: rebuilds não baixam tudo de novo.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl ${SERVICE} -am package -DskipTests && \
    cp ${SERVICE}/target/${SERVICE}.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
ARG INSTALL_FFMPEG=false
RUN if [ "$INSTALL_FFMPEG" = "true" ]; then apk add --no-cache ffmpeg; fi && \
    addgroup -S app && adduser -S app -G app && \
    mkdir -p /tmp/fiapx-processor && chown app:app /tmp/fiapx-processor
WORKDIR /app
COPY --from=build --chown=app:app /app.jar app.jar
USER app:app
# A JVM respeita o limite de memória do container (Kubernetes/compose).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "app.jar"]

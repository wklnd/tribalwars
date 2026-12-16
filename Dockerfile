# The whole game in one image (backend + frontend):
#   docker run -d -p 8080:8080 -v twlan2:/data ghcr.io/wklnd/tribalwars
# The build stages run on the build machine's own platform (the jar is the same everywhere); only the last stage is
# per architecture, so the arm64 image costs no emulated Gradle/npm build.
FROM --platform=$BUILDPLATFORM node:22-alpine AS frontend
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ .
RUN npm run build

FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS backend
WORKDIR /app
COPY backend/ .
COPY --from=frontend /app/dist/ src/main/resources/static/
RUN ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /app/build/libs/*.jar app.jar
# The save lives on the /data volume. The H2 console has no password: never on in a published image.
ENV SPRING_DATASOURCE_URL="jdbc:h2:file:/data/twlan2" \
    GAME_BACKUPDIR=/data/backups \
    SPRING_H2_CONSOLE_ENABLED=false
VOLUME /data
EXPOSE 8080
HEALTHCHECK --interval=1m --timeout=10s --start-period=3m CMD curl -fsS http://localhost:8080/api/worlds > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

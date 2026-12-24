# syntax=docker/dockerfile:1.7
# La app y el mapa en una imagen: Spring sirve el frontend compilado en el mismo puerto que la API.

FROM node:22.23.4-alpine@sha256:0e1754758c2df4cfa3e68d59e2e1b7374bb7fd9ea6328eaaacf15cc934af8202 AS web
WORKDIR /web
COPY web/package.json web/pnpm-lock.yaml web/pnpm-workspace.yaml ./
RUN corepack enable && pnpm install --frozen-lockfile
COPY web/ ./
RUN pnpm build

FROM eclipse-temurin:24.0.2_12-jdk-noble@sha256:dacac8e9a0df0d2bd24e702b4431132875c249930b70555ebd7ca285b5bee684 AS app
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY rutea-solver rutea-solver
COPY rutea-domain rutea-domain
COPY rutea-geo rutea-geo
COPY rutea-sim rutea-sim
COPY rutea-app rutea-app
COPY rutea-bench/pom.xml rutea-bench/pom.xml
COPY rutea-tools/pom.xml rutea-tools/pom.xml
COPY --from=web /web/dist rutea-app/src/main/resources/static
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw --batch-mode --no-transfer-progress -pl rutea-app -am package -DskipTests

FROM eclipse-temurin:24.0.2_12-jre-noble@sha256:b416d02335e702b0403ff280de9475a3348e29382285969c9d4e17862ce632e7
RUN useradd --system --uid 10001 rutea
WORKDIR /app
COPY --from=app /src/rutea-app/target/rutea-app-exec.jar rutea-app.jar
USER rutea
ENV SERVER_ADDRESS=0.0.0.0
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "rutea-app.jar"]

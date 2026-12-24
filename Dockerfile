# syntax=docker/dockerfile:1.7
# La app y el mapa en una imagen: Spring sirve el frontend compilado en el mismo puerto que la API.

FROM node:26.15.1-alpine@sha256:5f34ae846dc28d3666d2929d94301a3cf79ca946c36f467525ee869dfb171e33 AS web
WORKDIR /web
COPY web/package.json web/pnpm-lock.yaml web/pnpm-workspace.yaml ./
RUN corepack enable && pnpm install --frozen-lockfile
COPY web/ ./
RUN pnpm build

FROM eclipse-temurin:21.0.12.1_1-jdk-noble@sha256:57424b1d8eca9c4cf8a4fe226207027911f08d6758628891bf59fcfb53777029 AS app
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

FROM eclipse-temurin:21.0.12.1_1-jre-noble@sha256:cd35bb33859641c5374415826a5951845104093eaa401cbe9d3d9023444f1c13
RUN useradd --system --uid 10001 rutea
WORKDIR /app
COPY --from=app /src/rutea-app/target/rutea-app-exec.jar rutea-app.jar
USER rutea
ENV SERVER_ADDRESS=0.0.0.0
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "rutea-app.jar"]

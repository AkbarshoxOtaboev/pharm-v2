FROM node:22-bookworm-slim AS frontend
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /src
COPY backend/pom.xml backend/pom.xml
COPY backend/src backend/src
COPY --from=frontend /src/frontend/dist frontend/dist
WORKDIR /src/backend
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends tzdata \
    && ln -snf /usr/share/zoneinfo/Asia/Tashkent /etc/localtime \
    && echo Asia/Tashkent > /etc/timezone \
    && rm -rf /var/lib/apt/lists/*
COPY --from=api /src/backend/target/pharm-api-0.0.1-SNAPSHOT.jar /app/app.jar
EXPOSE 8080
ENV TZ=Asia/Tashkent
ENV JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Tashkent"
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "-Xms256m", "-Xmx1024m", "-jar", "/app/app.jar"]

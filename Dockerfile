FROM node:20-alpine AS frontend-builder
WORKDIR /workspace/frontend

COPY frontend/package*.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk-jammy AS backend-builder
WORKDIR /workspace

COPY backend/ ./backend/
COPY --from=frontend-builder /workspace/frontend/dist/ ./backend/src/main/resources/static/

RUN chmod +x ./backend/gradlew && cd backend && ./gradlew clean bootJar --no-daemon

FROM eclipse-temurin:21-jre-jammy AS runtime
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app --create-home app

COPY --from=backend-builder /workspace/backend/build/libs/*.jar /app/app.jar

RUN mkdir -p /app/uploads && chown -R app:app /app

USER app
EXPOSE 8070

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

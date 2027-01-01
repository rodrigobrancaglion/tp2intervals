# Build the Angular frontend.
FROM node:20-alpine AS frontend-builder
WORKDIR /app
COPY ui/package*.json ./
RUN npm ci
COPY ui/ .
RUN npm run build -- --configuration production --base-href=/

# Build Spring Boot and keep only the Playwright driver needed by this image.
FROM amazoncorretto:21-alpine AS builder
WORKDIR /build-app
ARG TARGETARCH
COPY . .

COPY --from=frontend-builder /app/dist/ui/browser/ /build-app/boot/src/main/resources/static/

RUN apk add --no-cache dos2unix python3 \
    && dos2unix boot/gradlew \
    && chmod +x boot/gradlew \
    && cd boot \
    && ./gradlew clean :bootJar --no-daemon \
    && cd /build-app \
    && PLAYWRIGHT_ARCH="$TARGETARCH" \
    && if [ "$PLAYWRIGHT_ARCH" = "amd64" ]; then PLAYWRIGHT_ARCH=x64; fi \
    && python3 jdktool/trim_playwright_driver.py \
         --os linux \
         --arch "$PLAYWRIGHT_ARCH" \
         --input boot/build/libs/tp2intervals.jar \
         --output /app.jar

# Runtime image.
FROM amazoncorretto:21-alpine
WORKDIR /app

RUN addgroup -g 1000 app \
    && adduser -D -u 1000 -G app app \
    && mkdir -p /app/data \
    && chown -R app:app /app

COPY --from=builder --chown=app:app /app.jar app.jar

USER app
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -jar app.jar --server.port=${PORT:-8080} --spring.datasource.url=${SPRING_DATASOURCE_URL:-jdbc:sqlite:/app/data/tp2intervals.sqlite}"]

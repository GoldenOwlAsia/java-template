# ---- Build ----
FROM eclipse-temurin:21-jdk-alpine AS build

WORKDIR /app

COPY mvnw ./
COPY .mvn ./.mvn
COPY pom.xml ./

RUN chmod +x mvnw \
    && ./mvnw -B -q dependency:go-offline -DskipTests

COPY src ./src

# Split the fat jar into layers (dependencies change far less often than app code), so a code-only
# change rebuilds and pushes just the small "application" layer. The extracted jar keeps the name of
# its source, so rename it first: the entrypoint runs application.jar.
RUN ./mvnw -B -q clean package -DskipTests \
    && APP_JAR="$(ls target/*.jar | grep -v '\.original$' | head -n 1)" \
    && cp "$APP_JAR" application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination /app/extracted

# ---- Runtime ----
FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S spring && adduser -S spring -G spring

WORKDIR /app

# Least to most frequently changed. Together they form application.jar + lib/.
COPY --from=build --chown=spring:spring /app/extracted/dependencies/ ./
COPY --from=build --chown=spring:spring /app/extracted/spring-boot-loader/ ./
COPY --from=build --chown=spring:spring /app/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=spring:spring /app/extracted/application/ ./

USER spring:spring

# Heap from the container memory limit, not the host's; crash (and get restarted) on OOM instead
# of limping on. Override JAVA_OPTS at deploy time to tune.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

# Without a profile the app would start as dev, which seeds admin/admin123.
ENV SPRING_PROFILES_ACTIVE=prod

# 8160 API, 8161 actuator (internal only: health, prometheus).
EXPOSE 8160 8161

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar application.jar"]

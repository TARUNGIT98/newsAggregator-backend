FROM eclipse-temurin:17-jdk AS build
WORKDIR /src

COPY pom.xml mvnw ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:resolve

COPY src src
RUN ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --create-home app
COPY --from=build /src/target/*.jar app.jar

# DJL downloads the embedding model and native libraries here on first use
ENV DJL_CACHE_DIR=/home/app/.djl.ai
USER app
EXPOSE 8080

# Sized for Render's 512 MB free instance: half the RAM for the heap (ONNX Runtime
# needs the rest off-heap), small thread stacks, serial GC and the C1 JIT for a quick start.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-XX:+UseSerialGC", "-Xss512k", \
            "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]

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
# glibc otherwise creates a malloc arena per thread, which bloats native memory
ENV MALLOC_ARENA_MAX=2
USER app
EXPOSE 8080

# Sized for Render's 512 MB free instance. The heap needs well under 100 MB; most memory
# goes to ONNX Runtime off-heap, so cap the heap, metaspace and code cache to leave it room.
# Serial GC, small stacks and the C1 JIT keep the footprint and startup down.
ENTRYPOINT ["java", "-Xmx128m", "-XX:MaxMetaspaceSize=128m", "-XX:ReservedCodeCacheSize=32m", \
            "-XX:+UseSerialGC", "-Xss512k", "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]

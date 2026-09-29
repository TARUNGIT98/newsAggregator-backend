FROM eclipse-temurin:17-jdk AS build

COPY pom.xml mvnw ./
COPY .mvn .mvn
RUN ./mvnw dependency:resolve

COPY src src
RUN ./mvnw package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR demo
COPY --from=build target/*.jar demo.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "demo.jar"]
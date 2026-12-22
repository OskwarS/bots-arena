FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
# A separate layer, so dependencies are downloaded again only when pom.xml changes.
RUN ./mvnw -B -q dependency:go-offline
COPY src src
# Tests run in the regular build; many of them measure time and would be unreliable here.
RUN ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 1000 arena && mkdir /data && chown arena /data
USER arena
WORKDIR /app
COPY --from=build /app/target/bots-arena.jar .
ENV DB_PATH=/data/arena.db
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "bots-arena.jar"]
CMD ["server"]

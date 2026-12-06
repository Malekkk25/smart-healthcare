# Contexte de build : la racine du dépôt (les contrats vivent dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/rassad.proto contracts/basira.graphql ./contracts/
COPY services/basira/pom.xml ./services/basira/pom.xml
COPY services/basira/src ./services/basira/src
WORKDIR /build/services/basira
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/basira/target/app.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

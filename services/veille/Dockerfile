# Contexte de build : la racine du dépôt (le contrat veille.proto vit dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/veille.proto ./contracts/veille.proto
COPY services/veille/pom.xml ./services/veille/pom.xml
COPY services/veille/src ./services/veille/src
WORKDIR /build/services/veille
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/veille/target/app.jar app.jar
EXPOSE 9090 9092
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

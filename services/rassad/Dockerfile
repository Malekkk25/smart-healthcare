# Contexte de build : la racine du dépôt (le contrat rassad.proto vit dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/rassad.proto ./contracts/rassad.proto
COPY services/rassad/pom.xml ./services/rassad/pom.xml
COPY services/rassad/src ./services/rassad/src
WORKDIR /build/services/rassad
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/rassad/target/app.jar app.jar
EXPOSE 9090 9092
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

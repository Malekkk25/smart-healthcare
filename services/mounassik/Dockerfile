# Contexte de build : la racine du dépôt (le contrat rassad.proto vit dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/rassad.proto ./contracts/rassad.proto
COPY services/mounassik/pom.xml ./services/mounassik/pom.xml
COPY services/mounassik/src ./services/mounassik/src
WORKDIR /build/services/mounassik
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/mounassik/target/app.jar app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

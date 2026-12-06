# Contexte de build : la racine du dépôt (le contrat veille.proto vit dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/veille.proto ./contracts/veille.proto
COPY services/regulation/pom.xml ./services/regulation/pom.xml
COPY services/regulation/src ./services/regulation/src
WORKDIR /build/services/regulation
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/regulation/target/app.jar app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

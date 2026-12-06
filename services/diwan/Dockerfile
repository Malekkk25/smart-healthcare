# Contexte de build : la racine du dépôt (le contrat WSDL vit dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/diwan ./contracts/diwan
COPY services/diwan/pom.xml ./services/diwan/pom.xml
COPY services/diwan/src ./services/diwan/src
WORKDIR /build/services/diwan
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/diwan/target/app.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

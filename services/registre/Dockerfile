# Contexte de build : la racine du dépôt (le contrat WSDL vit dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/registre ./contracts/registre
COPY services/registre/pom.xml ./services/registre/pom.xml
COPY services/registre/src ./services/registre/src
WORKDIR /build/services/registre
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/registre/target/app.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# Contexte de build : la racine du dépôt (les contrats vivent dans /contracts)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY contracts/veille.proto contracts/vigie.graphql ./contracts/
COPY services/vigie/pom.xml ./services/vigie/pom.xml
COPY services/vigie/src ./services/vigie/src
WORKDIR /build/services/vigie
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/services/vigie/target/app.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

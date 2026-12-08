# Annuaire UDDI v3 (Apache jUDDI 3.3.9 sur Tomcat 9, base Derby embarquée).
# Le paquet vient de Maven Central ; sa somme SHA-1 est vérifiée avant de l'utiliser.
FROM alpine:3.20 AS download
ARG JUDDI_VERSION=3.3.9
RUN apk add --no-cache curl unzip
WORKDIR /dl
RUN BASE=https://repo1.maven.org/maven2/org/apache/juddi/juddi-tomcat/${JUDDI_VERSION} \
 && curl -fsSL -o juddi.zip ${BASE}/juddi-tomcat-${JUDDI_VERSION}.zip \
 && echo "$(curl -fsSL ${BASE}/juddi-tomcat-${JUDDI_VERSION}.zip.sha1)  juddi.zip" | sha1sum -c - \
 && unzip -q juddi.zip \
 && mv juddi-tomcat-${JUDDI_VERSION} /dl/tomcat \
 && rm -rf /dl/tomcat/webapps/docs /dl/tomcat/webapps/examples /dl/tomcat/webapps/manager /dl/tomcat/webapps/host-manager

FROM eclipse-temurin:8-jre
COPY --from=download /dl/tomcat /opt/juddi
RUN chmod +x /opt/juddi/bin/*.sh
ENV CATALINA_HOME=/opt/juddi
EXPOSE 8080
# Les services UDDI sont sous /juddiv3/services/ (inquiry, publish, security...)
HEALTHCHECK --interval=15s --timeout=5s --start-period=90s --retries=10 \
  CMD curl -fs http://localhost:8080/juddiv3/ >/dev/null || exit 1
CMD ["/opt/juddi/bin/catalina.sh", "run"]

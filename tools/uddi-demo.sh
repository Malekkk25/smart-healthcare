#!/usr/bin/env bash
# Démonstration de l'annuaire UDDI (Apache jUDDI) : publie le service SOAP EhrService, puis le retrouve.
#   1. get_authToken  : le fournisseur s'authentifie (compte de démo uddi/uddi, annuaire limité à localhost)
#   2. save_business  : crée le fournisseur « Nabd »
#   3. save_service   : publie EhrService avec son adresse (accessPoint) et son WSDL (overviewURL)
#   4. find_service   : un client cherche le service par son nom
#   5. get_serviceDetail : il lit l'adresse et le WSDL à utiliser
# Prérequis : docker compose up -d uddi soap-ehr gateway, curl.
# Usage : bash tools/uddi-demo.sh [URL_UDDI]
set -u
UDDI="${1:-http://localhost:8099}/juddiv3/services"
ENDPOINT="http://localhost:8080/api/ehr"          # adresse d'appel : la gateway (JWT requis)
WSDL="http://localhost:8081/ws/ehr?wsdl"          # contrat WSDL publié par le service
NS='xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:uddi="urn:uddi-org:api_v3"'

uddi() { # uddi <service> <corps> -> réponse XML
  curl -s -X POST "$UDDI/$1" -H 'Content-Type: text/xml; charset=utf-8' \
    -d "<soapenv:Envelope $NS><soapenv:Body>$2</soapenv:Body></soapenv:Envelope>"
}
attr() { grep -o "$1=\"[^\"]\+\"" | head -n 1 | cut -d'"' -f2; }   # première valeur non vide de l'attribut
step() { printf '\n\033[1m%s\033[0m\n' "$1"; }

step "1. get_authToken"
AUTH=$(uddi security '<uddi:get_authToken userID="uddi" cred="uddi"/>' | sed -n 's/.*<[a-z0-9]*:*authInfo>\([^<]*\)<.*/\1/p')
if [ -z "$AUTH" ]; then echo "  Échec : annuaire injoignable ($UDDI) ?"; exit 1; fi
echo "  jeton obtenu"

step "2. Le service EhrService est-il déjà publié ?"
KEY=$(uddi inquiry '<uddi:find_service><uddi:name>EhrService</uddi:name></uddi:find_service>' | attr serviceKey)
if [ -n "$KEY" ]; then
  echo "  oui : $KEY (publication ignorée)"
else
  echo "  non : publication"
  step "3a. save_business : fournisseur Nabd"
  BKEY=$(uddi publish "<uddi:save_business><uddi:authInfo>$AUTH</uddi:authInfo><uddi:businessEntity businessKey=\"\"><uddi:name>Nabd</uddi:name><uddi:description xml:lang=\"fr\">Plateforme de sante connectee Nabd</uddi:description></uddi:businessEntity></uddi:save_business>" | attr businessKey)
  echo "  businessKey = $BKEY"

  step "3b. save_service : EhrService (adresse + WSDL)"
  RESP=$(uddi publish "<uddi:save_service><uddi:authInfo>$AUTH</uddi:authInfo><uddi:businessService serviceKey=\"\" businessKey=\"$BKEY\"><uddi:name>EhrService</uddi:name><uddi:description xml:lang=\"fr\">Dossier de soins : droits, feuilles de soins, historique, comparaison de contrats</uddi:description><uddi:bindingTemplates><uddi:bindingTemplate bindingKey=\"\" serviceKey=\"\"><uddi:description xml:lang=\"fr\">SOAP 1.1 document/literal via la gateway</uddi:description><uddi:accessPoint useType=\"endPoint\">$ENDPOINT</uddi:accessPoint><uddi:tModelInstanceDetails><uddi:tModelInstanceInfo tModelKey=\"uddi:uddi.org:transport:http\"><uddi:instanceDetails><uddi:overviewDoc><uddi:overviewURL useType=\"wsdlInterface\">$WSDL</uddi:overviewURL></uddi:overviewDoc></uddi:instanceDetails></uddi:tModelInstanceInfo></uddi:tModelInstanceDetails></uddi:bindingTemplate></uddi:bindingTemplates></uddi:businessService></uddi:save_service>")
  KEY=$(echo "$RESP" | attr serviceKey)
  echo "  serviceKey = $KEY"
  if [ -z "$KEY" ]; then echo "  Échec de la publication : $(echo "$RESP" | sed -n 's/.*<faultstring>\([^<]*\)<.*/\1/p')"; exit 1; fi
fi

step "4. find_service : un client cherche « Ehr% »"
uddi inquiry '<uddi:find_service><uddi:findQualifiers><uddi:findQualifier>approximateMatch</uddi:findQualifier></uddi:findQualifiers><uddi:name>Ehr%</uddi:name></uddi:find_service>' | sed 's/></>\n</g' | grep -E 'serviceInfo |<[a-z0-9]*:*name' | sed 's/^/  /'

step "5. get_serviceDetail : adresse et contrat à utiliser"
uddi inquiry "<uddi:get_serviceDetail><uddi:serviceKey>$KEY</uddi:serviceKey></uddi:get_serviceDetail>" \
  | sed 's/></>\n</g' | grep -E 'accessPoint|overviewURL' | sed 's/^/  /'
echo

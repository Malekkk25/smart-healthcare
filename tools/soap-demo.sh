#!/usr/bin/env bash
# Démonstration pas à pas du service SOAP EHR, via la gateway (JWT + sécurité des rôles).
# Prérequis : docker compose up -d, curl. Usage : bash tools/soap-demo.sh [URL_GATEWAY]
set -u
GW="${1:-http://localhost:8080}"
cd "$(dirname "$0")/.."
PASS="$(grep -E '^DEMO_PASSWORD=' .env | cut -d= -f2-)"

token() { # token <utilisateur> -> jeton JWT
  curl -s -X POST "$GW/api/auth/login" -H 'Content-Type: application/json' \
    -d "{\"username\":\"$1\",\"password\":\"$PASS\"}" | sed 's/.*"token":"\([^"]*\)".*/\1/'
}

soap() { # soap <utilisateur> <operation> <corps de la requête>
  local body="<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:ehr=\"http://nabd.tn/ehr\"><soapenv:Body><ehr:$2Request>$3</ehr:$2Request></soapenv:Body></soapenv:Envelope>"
  local out code
  out=$(curl -s -w '\n%{http_code}' -X POST "$GW/api/ehr" -H "Authorization: Bearer $(token "$1")" \
    -H 'Content-Type: text/xml; charset=utf-8' -H "SOAPAction: \"http://nabd.tn/ehr/$2\"" -d "$body")
  code=$(printf '%s' "$out" | tail -n 1)
  printf '  -> HTTP %s\n' "$code"
  printf '%s' "$out" | sed '$d' | sed 's/></>\n</g' | sed -n '/Body>/,/\/.*Body>/p' | grep -v 'Body>' | sed 's/^/     /'
  echo
}

step() { printf '\n\033[1m%s\033[0m\n' "$1"; }

step "1. checkCoverage : le patient1 est-il couvert pour l'acte CS (consultation spécialiste) ?"
soap patient1 checkCoverage '<ehr:patientId>PAT-000002</ehr:patientId><ehr:codeActe>CS</ehr:codeActe>'

step "2. submitClaim : le patient1 déclare une consultation CS"
soap patient1 submitClaim '<ehr:patientId>PAT-000002</ehr:patientId><ehr:codeActe>CS</ehr:codeActe><ehr:dateActe>2026-12-01</ehr:dateActe><ehr:montant>35.000</ehr:montant><ehr:praticienId>DOC-001</ehr:praticienId>'

step "3. getCareHistory : historique des actes certifiés de PAT-000002"
soap patient1 getCareHistory '<ehr:patientId>PAT-000002</ehr:patientId>'

step "4. compareBenefits : comparaison de deux contrats (PEC-2025-001 et PEC-2026-007)"
soap patient1 compareBenefits '<ehr:patientId>PAT-000002</ehr:patientId><ehr:priseEnChargeIdA>PEC-2025-001</ehr:priseEnChargeIdA><ehr:priseEnChargeIdB>PEC-2026-007</ehr:priseEnChargeIdB>'

step "5. Sécurité : patient1 demande le dossier de PAT-000004 (attendu : HTTP 403)"
soap patient1 getCareHistory '<ehr:patientId>PAT-000004</ehr:patientId>'

step "6. Le médecin peut lire le dossier de PAT-000004 (attendu : HTTP 200)"
soap medecin getCareHistory '<ehr:patientId>PAT-000004</ehr:patientId>'

step "7. Erreur métier : patient inconnu PAT-000099 (attendu : UnknownPatientFault)"
soap medecin checkCoverage '<ehr:patientId>PAT-000099</ehr:patientId><ehr:codeActe>CS</ehr:codeActe>'

step "8. Erreur métier : couverture expirée PAT-000010 (attendu : CoverageExpiredFault)"
soap medecin checkCoverage '<ehr:patientId>PAT-000010</ehr:patientId><ehr:codeActe>CS</ehr:codeActe>'

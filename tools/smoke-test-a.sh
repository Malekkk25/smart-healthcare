#!/usr/bin/env bash
# Test de bout en bout de la Partie 1 (A), à travers la Gateway : sécurité, REST, SOAP, urgences.
# Prérequis : docker compose up -d (postgres, registre, guichet, passerelle), curl et jq.
# Usage : bash tools/smoke-test-a.sh [URL_GATEWAY]
set -u
GW="${1:-http://localhost:8080}"
cd "$(dirname "$0")/.."
PASS="$(grep -E '^DEMO_PASSWORD=' .env | cut -d= -f2-)"

ok=0; ko=0
BODY=""; CODE=""

req() { # req METHOD PATH [JSON] [TOKEN] [CONTENT_TYPE]
  local m="$1" p="$2" d="${3:-}" t="${4:-}" ct="${5:-application/json}"
  local args=(-s -o /tmp/sh_body -w '%{http_code}' -X "$m" "$GW$p" -H "X-Correlation-Id: smoke-$RANDOM")
  [ -n "$t" ] && args+=(-H "Authorization: Bearer $t")
  [ -n "$d" ] && args+=(-H "Content-Type: $ct" --data-binary "$d")
  CODE=$(curl "${args[@]}"); BODY=$(cat /tmp/sh_body)
}
check() { # check "description" expected actual
  if [ "$2" = "$3" ]; then ok=$((ok+1)); printf '  \033[32mOK\033[0m   %s\n' "$1"
  else ko=$((ko+1)); printf '  \033[31mKO\033[0m   %s (attendu: %s, obtenu: %s)\n' "$1" "$2" "$3"; fi
}
login() { req POST /api/auth/login "{\"username\":\"$1\",\"password\":\"$PASS\"}"; echo "$BODY" | jq -r .token; }
xv() { python -c 'import sys,xml.etree.ElementTree as E
r=E.fromstring(sys.stdin.read())
t=lambda n: next((e.text or "" for e in r.iter() if e.tag.split("}")[-1]==n), "")
print(" ".join(t(n) for n in sys.argv[1:]))' "$@"; }
xc() { python -c 'import sys,xml.etree.ElementTree as E
r=E.fromstring(sys.stdin.read())
print(sum(1 for e in r.iter() if e.tag.split("}")[-1]==sys.argv[1]))' "$1"; }
soap() { # soap OPERATION '<registre:champ>..</registre:champ>' TOKEN
  req POST /api/registre "<?xml version=\"1.0\"?><soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:registre=\"http://nabd.tn/registre\"><soapenv:Body><registre:$1Request>$2</registre:$1Request></soapenv:Body></soapenv:Envelope>" "$3" "text/xml; charset=utf-8"
}

echo "== Authentification"
req POST /api/auth/login "{\"username\":\"patient1\",\"password\":\"mauvais\"}"
check "login refusé (mauvais mot de passe) -> 401" 401 "$CODE"
check "erreur au format commun (code)" NON_AUTHENTIFIE "$(echo "$BODY" | jq -r .code)"
check "erreur au format commun (correlationId présent)" true "$(echo "$BODY" | jq 'has("correlationId")')"
TP=$(login patient1); TP2=$(login patient2); TM=$(login medecin); TA=$(login admin)
check "jeton patient1 émis" true "$([ "${#TP}" -gt 40 ] && echo true || echo false)"
check "claims du jeton (role, patientId)" "PATIENT PAT-000002" "$(echo "$TP" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null | jq -r '"\(.role) \(.patientId)"')"
req GET /api/guichet/disponibilites
check "sans jeton -> 401" 401 "$CODE"
req GET /api/guichet/disponibilites "" "jeton.invalide.xxx"
check "jeton falsifié -> 401" 401 "$CODE"

echo "== Rôles et accès aux données"
req GET /api/guichet/assures/PAT-000002 "" "$TP"; check "patient1 lit son profil -> 200" 200 "$CODE"
req GET /api/guichet/assures/PAT-000004 "" "$TP"; check "patient1 lit le profil d'un autre -> 403" 403 "$CODE"
req GET "/api/guichet/rendezvous?patientId=PAT-000004" "" "$TP"; check "patient1 liste les RDV d'un autre -> 403" 403 "$CODE"
req GET /api/guichet/assures "" "$TP"; check "patient liste tous les patients -> 403" 403 "$CODE"
req GET /api/guichet/assures "" "$TM"; check "médecin liste les patients -> 200" 200 "$CODE"
check "20 patients" 20 "$(echo "$BODY" | jq length)"
req GET "/api/guichet/assures?service=cardiologie&niveauRisque=ELEVE" "" "$TM"
check "filtres service + risque (tous cardiologie/ELEVE)" true "$(echo "$BODY" | jq 'all(.[]; .service=="cardiologie" and .niveauRisque=="ELEVE")')"
req GET /api/guichet/secours/vehicules "" "$TP"; check "patient liste les ambulances -> 403" 403 "$CODE"
req PUT /api/guichet/assures/PAT-000002 '{"nom":"X","prenom":"Y","sexe":"M","dateNaissance":"1950-01-01"}' "$TM"
check "médecin modifie un patient -> 403" 403 "$CODE"

echo "== REST : créneaux et rendez-vous"
DEMAIN=$(date -d tomorrow +%F 2>/dev/null || date -v+1d +%F)
req GET "/api/guichet/disponibilites?doctorId=DOC-001&date=$DEMAIN" "" "$TP"
check "créneaux du lendemain -> 200" 200 "$CODE"
SLOT=$(echo "$BODY" | jq -r '[.[] | select(.urgence==false)][0].id')
check "un créneau libre existe" true "$([ -n "$SLOT" ] && [ "$SLOT" != null ] && echo true || echo false)"
req POST /api/guichet/rendezvous "{\"patientId\":\"PAT-000002\",\"slotId\":\"$SLOT\",\"motif\":\"Test de bout en bout\"}" "$TP"
check "création de rendez-vous -> 201" 201 "$CODE"
APT=$(echo "$BODY" | jq -r .id)
check "lien de visio Jitsi présent" true "$(echo "$BODY" | jq '.visioUrl | startswith("https://meet.jit.si/Nabd-")')"
check "identifiant APT-AAAA-NNNNNN" true "$(echo "$APT" | grep -Eq '^APT-[0-9]{4}-[0-9]{6}$' && echo true || echo false)"
req POST /api/guichet/rendezvous "{\"patientId\":\"PAT-000002\",\"slotId\":\"$SLOT\"}" "$TP"
check "même créneau réservé deux fois -> 409" 409 "$CODE"
check "code CRENEAU_INDISPONIBLE" CRENEAU_INDISPONIBLE "$(echo "$BODY" | jq -r .code)"
req POST /api/guichet/rendezvous "{\"patientId\":\"PAT-000004\",\"slotId\":\"$SLOT\"}" "$TP"
check "patient1 réserve pour un autre patient -> 403" 403 "$CODE"
req POST /api/guichet/rendezvous '{"patientId":"oups"}' "$TP"
check "corps invalide -> 400" 400 "$CODE"
req GET "/api/guichet/rendezvous?patientId=PAT-000002" "" "$TP"
check "le RDV apparaît dans la liste du patient" true "$(echo "$BODY" | jq --arg a "$APT" 'any(.[]; .id==$a)')"
req PUT "/api/guichet/rendezvous/$APT" '{"motif":"Motif modifie"}' "$TP"
check "modification du motif -> 200" "Motif modifie" "$(echo "$BODY" | jq -r .motif)"
req GET "/api/guichet/rendezvous/$APT" "" "$TP2"
check "patient2 lit le RDV de patient1 -> 403" 403 "$CODE"
req GET "/api/guichet/agenda?doctorId=DOC-001" "" "$TM"
check "médecin lit son agenda -> 200" 200 "$CODE"
check "agenda : consultation du patient avec lien de visio" true "$(echo "$BODY" | jq --arg a "$APT" 'any(.[]; .id==$a and (.visioUrl|startswith("https://")) and (.patientNom|length)>0)')"
req GET "/api/guichet/agenda?doctorId=DOC-001" "" "$TP"
check "patient lit l'agenda d'un médecin -> 403" 403 "$CODE"
# consultation terminée : on réserve un second créneau pour ne pas gêner le test d'annulation plus bas
req GET "/api/guichet/disponibilites?doctorId=DOC-001&date=$DEMAIN" "" "$TP"
SLOT2=$(echo "$BODY" | jq -r --arg s "$SLOT" '[.[] | select(.urgence==false and .id != $s)][0].id')
req POST /api/guichet/rendezvous "{\"patientId\":\"PAT-000002\",\"slotId\":\"$SLOT2\",\"motif\":\"Consultation a clore\"}" "$TP"
APT2=$(echo "$BODY" | jq -r .id)
req POST "/api/guichet/rendezvous/$APT2/terminer" "" "$TP"
check "patient termine une consultation -> 403" 403 "$CODE"
req POST "/api/guichet/rendezvous/$APT2/terminer" "" "$TM"
check "médecin termine la consultation -> 200 TERMINE" "200 TERMINE" "$CODE $(echo "$BODY" | jq -r .statut)"
req POST "/api/guichet/rendezvous/$APT2/terminer" "" "$TM"
check "terminer deux fois : idempotent -> 200" 200 "$CODE"
req DELETE "/api/guichet/rendezvous/$APT2" "" "$TP"
check "annuler une consultation terminée -> 409" 409 "$CODE"
req GET "/api/guichet/agenda?doctorId=DOC-001" "" "$TM"
check "agenda : la consultation terminée est affichée sans lien de visio" true "$(echo "$BODY" | jq --arg a "$APT2" 'any(.[]; .id==$a and .statut=="TERMINE" and (.visioUrl==null))')"
req DELETE "/api/guichet/rendezvous/$APT" "" "$TP"; check "annulation -> 204" 204 "$CODE"
req GET "/api/guichet/disponibilites?doctorId=DOC-001&date=$DEMAIN" "" "$TP"
check "le créneau est de nouveau libre" true "$(echo "$BODY" | jq --arg s "$SLOT" 'any(.[]; .id==$s)')"
req GET /api/guichet/rendezvous/APT-0000-000000 "" "$TM"; check "RDV inconnu -> 404" 404 "$CODE"
req GET /api/guichet/assures/PAT-000002/ordonnances "" "$TP"
check "ordonnances de PAT-000002 (>=1, médicaments présents)" true "$(echo "$BODY" | jq 'length>=1 and (.[0].medicaments|length)>=1')"

echo "== Vue FHIR (lecture seule)"
req GET /api/guichet/fhir/Patient/PAT-000002 "" "$TP"
check "FHIR Patient : resourceType et genre" "Patient male" "$(echo "$BODY" | jq -r '"\(.resourceType) \(.gender)"')"
req GET "/api/guichet/fhir/MedicationRequest?patient=PAT-000002" "" "$TP"
check "FHIR MedicationRequest : Bundle searchset non vide" true "$(echo "$BODY" | jq '.resourceType=="Bundle" and .type=="searchset" and .total>=1')"
req GET "/api/guichet/fhir/Appointment?patient=PAT-000002" "" "$TP"
check "FHIR Appointment : Bundle" Bundle "$(echo "$BODY" | jq -r .resourceType)"
req GET /api/guichet/fhir/Patient/PAT-000004 "" "$TP"; check "FHIR : patient1 lit un autre patient -> 403" 403 "$CODE"
req GET "/api/guichet/fhir/MedicationRequest?patient=PAT-000004" "" "$TP"; check "FHIR : ordonnances d'un autre patient -> 403" 403 "$CODE"

echo "== SOAP via la Gateway (relais)"
soap controlerAffiliation '<registre:patientId>PAT-000002</registre:patientId><registre:codeActe>CS</registre:codeActe>' "$TP"
check "controlerAffiliation -> 200" 200 "$CODE"
check "droitsOuverts=true et taux=80" "true 80" "$(echo "$BODY" | xv droitsOuverts tauxRemboursement)"
soap controlerAffiliation '<registre:patientId>PAT-000002</registre:patientId><registre:codeActe>XX</registre:codeActe>' "$TP"
check "acte hors nomenclature -> droitsOuverts=false" false "$(echo "$BODY" | xv droitsOuverts)"
soap controlerAffiliation '<registre:patientId>PAT-000010</registre:patientId><registre:codeActe>C</registre:codeActe>' "$TP"
check "droits expirés -> SOAP Fault 500" 500 "$CODE"
check "détail AffiliationExpireeFault" true "$(echo "$BODY" | grep -q 'AffiliationExpireeFault' && echo true || echo false)"
soap controlerAffiliation '<registre:patientId>PAT-000099</registre:patientId><registre:codeActe>C</registre:codeActe>' "$TP"
check "patient inconnu -> SOAP Fault 500" 500 "$CODE"
check "détail AssureInconnuFault" true "$(echo "$BODY" | grep -q 'AssureInconnuFault' && echo true || echo false)"
soap soumettreRemboursement '<registre:patientId>PAT-000002</registre:patientId><registre:codeActe>CS</registre:codeActe><registre:dateActe>2026-11-20</registre:dateActe><registre:montant>35.000</registre:montant><registre:praticienId>DOC-001</registre:praticienId>' "$TP"
check "soumettreRemboursement -> 200" 200 "$CODE"
check "remboursé 28.000 (35 x 80 %), statut EMISE" "28.000 EMISE" "$(echo "$BODY" | xv montantRembourse statut)"
soap lireHistoriqueSoins '<registre:patientId>PAT-000002</registre:patientId>' "$TP"
check "historique contient au moins 3 actes" true "$([ "$(echo "$BODY" | xc acte)" -ge 3 ] && echo true || echo false)"
soap evaluerGaranties '<registre:patientId>PAT-000002</registre:patientId><registre:priseEnChargeIdA>PEC-2025-001</registre:priseEnChargeIdA><registre:priseEnChargeIdB>PEC-2026-007</registre:priseEnChargeIdB>' "$TP"
check "evaluerGaranties : 3 différences" 3 "$(echo "$BODY" | xc difference)"
soap controlerAffiliation '<registre:patientId>PAT-000002</registre:patientId><registre:codeActe>C</registre:codeActe>' ""
check "SOAP sans jeton -> 401" 401 "$CODE"
echo "== WS-Security (UsernameToken)"
DIRECT='<?xml version="1.0"?><soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:registre="http://nabd.tn/registre"><soapenv:Body><registre:controlerAffiliationRequest><registre:patientId>PAT-000002</registre:patientId><registre:codeActe>CS</registre:codeActe></registre:controlerAffiliationRequest></soapenv:Body></soapenv:Envelope>'
CODE_DIRECT=$(curl -s -o /tmp/sh_direct -w '%{http_code}' -X POST http://localhost:8081/ws/registre -H 'Content-Type: text/xml' --data-binary "$DIRECT")
check "SOAP direct sans en-tête de sécurité refusé (Fault)" "500 true" "$CODE_DIRECT $(grep -qi 'Fault' /tmp/sh_direct && ! grep -q 'droitsOuverts' /tmp/sh_direct && echo true || echo false)"
FORGE='<?xml version="1.0"?><soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:registre="http://nabd.tn/registre"><soapenv:Header><wsse:Security xmlns:wsse="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd"><wsse:UsernameToken><wsse:Username>registre-client</wsse:Username><wsse:Password>mauvais</wsse:Password></wsse:UsernameToken></wsse:Security></soapenv:Header><soapenv:Body><registre:controlerAffiliationRequest><registre:patientId>PAT-000002</registre:patientId><registre:codeActe>CS</registre:codeActe></registre:controlerAffiliationRequest></soapenv:Body></soapenv:Envelope>'
check "SOAP direct avec un mauvais mot de passe refusé" 500 "$(curl -s -o /dev/null -w '%{http_code}' -X POST http://localhost:8081/ws/registre -H 'Content-Type: text/xml' --data-binary "$FORGE")"
req POST /api/registre "$FORGE" "$TP" "text/xml; charset=utf-8"
check "via la Gateway, un en-tête forgé par le client est remplacé : appel accepté" true "$(echo "$BODY" | grep -q 'droitsOuverts' && echo true || echo false)"
check "en-tête WS-Security rejoué (même nonce) : 1er envoi accepté, 2e refusé" "200 500" "$(python tools/test-wss-replay.py)"
check "le WSDL reste accessible sans jeton de sécurité" 200 "$(curl -s -o /dev/null -w '%{http_code}' 'http://localhost:8081/ws/registre?wsdl')"
req GET "/api/registre?wsdl" "" "$TP"
check "WSDL servi via la Gateway" true "$(echo "$BODY" | grep -q 'RegistreService' && echo true || echo false)"

echo "== Urgences (POST /secours/mobilisation)"
ALERT=$(python -c 'import uuid;print(uuid.uuid4())')
PAYLOAD="{\"patientId\":\"PAT-000004\",\"alertId\":\"$ALERT\",\"severity\":\"CRITIQUE\",\"location\":{\"latitude\":36.8065,\"longitude\":10.1815}}"
req POST /api/guichet/secours/mobilisation "$PAYLOAD" "$TP"; check "patient déclenche une urgence -> 403" 403 "$CODE"
req POST /api/guichet/secours/mobilisation "$PAYLOAD" "$TM"; check "médecin déclenche une urgence -> 201" 201 "$CODE"
D1=$(echo "$BODY" | jq -r .dispatchId)
check "réponse : dispatchId + (ambulanceId et eta) ou fallbackAppointmentId" true "$(echo "$BODY" | jq '(.dispatchId|test("^DSP-")) and ((.ambulanceId!=null and .etaMinutes>=1) or (.fallbackAppointmentId!=null))')"
req POST /api/guichet/secours/mobilisation "$PAYLOAD" "$TM"
check "idempotence : même alertId -> même dispatchId" "$D1" "$(echo "$BODY" | jq -r .dispatchId)"
FALLBACK=""
for i in 1 2 3 4 5; do
  req POST /api/guichet/secours/mobilisation "{\"patientId\":\"PAT-00000$i\",\"alertId\":\"smoke-$RANDOM-$i-$$\",\"severity\":\"ELEVEE\",\"location\":{\"latitude\":36.80,\"longitude\":10.18}}" "$TM"
  FALLBACK=$(echo "$BODY" | jq -r '.fallbackAppointmentId // empty'); [ -n "$FALLBACK" ] && break
done
check "ambulances épuisées -> bascule sur un créneau d'urgence" true "$([ -n "$FALLBACK" ] && echo true || echo false)"
check "repli : ambulanceId et etaMinutes nuls" "null null" "$(echo "$BODY" | jq -r '"\(.ambulanceId) \(.etaMinutes)"')"
req POST /api/guichet/secours/mobilisation '{"patientId":"PAT-000999","alertId":"x-unknown","severity":"CRITIQUE","location":{"latitude":36.8,"longitude":10.1}}' "$TM"
check "patient inconnu -> 404" 404 "$CODE"
req POST /api/guichet/secours/mobilisation '{"patientId":"PAT-000004","alertId":"x-bad","severity":"URGENT","location":{"latitude":36.8,"longitude":10.1}}' "$TM"
check "gravité invalide -> 400" 400 "$CODE"
req GET /api/guichet/secours/vehicules "" "$TA"
check "ambulances listées avec position" true "$(echo "$BODY" | jq 'length==5 and all(.[]; .position.latitude!=null)')"

echo "== Routes de B (services non démarrés) et erreurs"
req GET /api/regulation/interventions/x "" "$TP"; check "patient -> orchestrateur : 403" 403 "$CODE"
req GET /api/regulation/interventions/x "" "$TA"
if [ "$CODE" = 503 ]; then
  check "orchestrateur arrêté -> 503 SERVICE_INDISPONIBLE" SERVICE_INDISPONIBLE "$(echo "$BODY" | jq -r .code)"
else
  echo "  --   orchestrateur répond (code $CODE) : service de B démarré"
fi
echo "== Services de B (stubs ou vrais services) : exécuté seulement s'ils répondent"
req POST /api/vigie/graphql '{"query":"{ dossierClinique(id:\"PAT-000004\") { nom dernierReleve { heartRate } } }"}' "$TM"
if [ "$CODE" = 200 ]; then
  check "GraphQL via la Gateway : patient PAT-000004" Bouzid "$(echo "$BODY" | jq -r .data.dossierClinique.nom)"
  req POST /api/vigie/graphql '{"query":"{ patientsSuivis(filtre:{niveauRisque:ELEVE}){ id } }"}' "$TM"
  check "GraphQL : filtre niveauRisque" true "$(echo "$BODY" | jq '(.data.patientsSuivis|length)>0')"
  req POST /api/vigie/graphql '{"query":"{ patients { id } }"}' "$TP"; check "GraphQL interdit au patient -> 403" 403 "$CODE"
  req GET /api/regulation/interventions "" "$TA"; check "orchestrateur : liste des interventions -> 200" 200 "$CODE"
else
  echo "  --   GraphQL de B non démarré (code $CODE) : lancez docker compose --profile stubs up -d"
fi
echo "== Observabilité"
req GET /actuator/prometheus
check "métriques Prometheus de la Gateway" true "$(echo "$BODY" | grep -q '^jvm_memory_used_bytes' && echo true || echo false)"
req GET /api/inconnu "" "$TA"; check "route inconnue -> 404 au format commun" RESSOURCE_INTROUVABLE "$(echo "$BODY" | jq -r .code)"
curl -s -D - -o /dev/null "$GW/actuator/health" -H "X-Correlation-Id: abc-123" | grep -qi '^X-Correlation-Id: abc-123' \
  && check "X-Correlation-Id repris dans la réponse" ok ok || check "X-Correlation-Id repris dans la réponse" ok ko

echo
echo "Résultat : $ok réussis, $ko échecs"
[ "$ko" -eq 0 ]

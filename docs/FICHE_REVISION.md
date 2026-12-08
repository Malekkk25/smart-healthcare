# Nabd : fiche de révision pour la soutenance

Cette fiche sert à répondre aux questions du jury. Elle suit quatre blocs : **le fonctionnel**, **les notions techniques communes** (contrat, tests, sécurité…), **la partie de Malek** (A) et **la partie de Nour** (B), avec pour chaque fichier son idée principale.

> Répartition : Malek a fait le socle, les contrats SOAP et REST, les services `soap-ehr` et `rest-portal`, la `gateway` et la `web-client`. Nour a écrit les contrats gRPC, GraphQL et de l'orchestrateur (`telemetry.proto`, `dashboard.graphql`, `workflow-api.md`) ; les services correspondants (`grpc-telemetry`, `graphql-dashboard`, `orchestrator`, `ai-triage`, `sensor-simulator`) ont été implémentés d'après ses contrats. **Nour doit relire et comprendre son code (section 5) avant la soutenance.**

---

## 1. Le fonctionnel en 2 minutes

**Nabd** (« pouls » en arabe) est une plateforme de santé connectée : suivi à distance des patients, détection automatique d'une urgence, envoi d'une ambulance, fiche d'intervention pour le médecin.

### Les 3 utilisateurs

| Rôle | Compte de démo | Ce qu'il fait |
|---|---|---|
| Patient | `patient1`, `patient2` | prend rendez-vous (avec lien de visio), voit ses ordonnances et ses droits CNAM, son profil |
| Médecin | `medecin` | voit sa patientèle, les alertes en direct, les interventions, la carte des secours, son agenda de consultations, les statistiques |
| Administrateur | `admin` | supervise les interventions, la flotte d'ambulances, les créneaux, les statistiques |

### Le scénario phare (la démo)

1. Des **capteurs virtuels** envoient les constantes vitales d'un patient (pouls, saturation, tension…).
2. Le service **grpc-telemetry** calcule le score médical **NEWS2** et détecte une dégradation (seuil critique ou tendance qui monte).
3. Il émet une **alerte** ; le **tableau du médecin** la reçoit en direct (WebSocket).
4. Le service **orchestrator** (orchestrateur) ouvre une **intervention en 4 étapes** :
   1. **DETECTION** : on enregistre l'alerte ;
   2. **COVERAGE** : on vérifie les droits d'assurance (SOAP) ;
   3. **DISPATCH** : on envoie l'ambulance la plus proche (REST) ;
   4. **PATIENT_RECORD** : on assemble la fiche (GraphQL) + un résumé IA (`ai-triage`) et on la pousse au médecin.
5. Si un service tombe, chaque étape a un **repli** : l'intervention continue en mode dégradé, les secours partent quand même.

### Règles métier à retenir

- **L'assurance ne bloque jamais les secours** : la vérification des droits sert à la facturation.
- **Un SOAP Fault métier (droits expirés, patient inconnu) est un résultat, pas une panne.**
- **Une alerte n'ouvre qu'une seule intervention** (idempotence).
- **Une seule source d'alertes** : le service gRPC `grpc-telemetry`.

---

## 2. Architectures

Les schémas sont dans `docs/architecture/` (SVG). Code couleur : vert = partie A (Malek), orange = partie B (Nour), violet = outil, bleu = gateway et client, gris = base de données.

### 2.1 Vue d'ensemble

![Vue d'ensemble](architecture/01-vue-ensemble.svg)

Le navigateur n'atteint que la gateway. Elle route vers quatre services : `soap-ehr` (SOAP), `rest-portal` (REST), `graphql-dashboard` (GraphQL) et `orchestrator` (orchestrateur). Les capteurs alimentent `grpc-telemetry` en gRPC ; `grpc-telemetry` pousse les alertes vers `orchestrator` et `graphql-dashboard` ; `orchestrator` appelle `ai-triage` pour le résumé IA. Chaque service qui stocke a sa base dans le même serveur PostgreSQL.

### 2.2 L'intervention d'urgence

![Intervention d'urgence](architecture/02-workflow-urgence.svg)

![Chaîne complète](architecture/12-chaine-complete.svg)

### 2.3 Architecture de chaque service

**`soap-ehr` : SOAP.** Le WSDL génère les classes ; `WsConfig` publie le service et protège l'accès (WS-Security) ; `EhrServiceImpl` porte la logique ; les données sont en SQL via JDBC.

![soap-ehr](architecture/03-soap-ehr.svg)

**`rest-portal` : REST.** Architecture en couches classique : filtres, contrôleurs, services, accès aux données. Toutes les erreurs passent par un gestionnaire unique au format commun.

![rest-portal](architecture/04-rest-portal.svg)

**`gateway` : API Gateway.** Une chaîne de filtres (corrélation, CORS, limitation de débit, autorisation, sceau WS-Security) puis le routage.

![gateway](architecture/05-gateway.svg)

**`web-client` : client web.** Pages par rôle, un seul client d'API, tout passe par la gateway.

![web-client](architecture/06-web-client.svg)

**`grpc-telemetry` : gRPC.** Le contrat `telemetry.proto` est implémenté par `TelemetryGrpcService`, qui délègue à `TelemetryService` (validation, NEWS2, décision, dédoublonnage, diffusion).

![grpc-telemetry](architecture/07-grpc-telemetry.svg)

**`graphql-dashboard` : GraphQL.** Une requête agrège trois sources (profil et ordonnances en REST, constantes et alertes en gRPC) ; les erreurs sont partielles et ciblées.

![graphql-dashboard](architecture/08-graphql-dashboard.svg)

**`orchestrator` : orchestrateur.** `InterventionEngine` pilote les 4 étapes en passant par des ports (`Ports`), ce qui permet de tester sans réseau et d'isoler fault métier et panne.

![orchestrator](architecture/09-orchestrator.svg)

**`ai-triage` : service IA.**

![ai-triage](architecture/10-ai-triage.svg)

**`sensor-simulator` : simulateur.**

![sensor-simulator](architecture/11-sensor-simulator.svg)

### 2.4 Sécurité et déploiement

![Sécurité](architecture/13-securite.svg)

![Déploiement](architecture/14-deploiement.svg)

---

## 3. Notions techniques communes

### 3.1 Architecture orientée services (SOA)

- 7 services Java/Python + 1 client web + 1 base PostgreSQL (4 bases logiques : une par service qui stocke).
- Chaque service a **une responsabilité** et **sa propre base** ; ils ne partagent pas de tables, ils s'appellent par leurs **contrats**.
- **Le navigateur ne parle qu'à la gateway** (jamais gRPC, jamais directement un service).
- Tout est lancé par `docker-compose.yml` (profils `demo` pour le simulateur, `observability` pour Prometheus et Grafana).

### 3.2 La notion de **contrat** (à bien maîtriser)

Un **contrat d'interface** décrit, avant tout code, ce qu'un service accepte et renvoie. Les deux équipes (A et B) se sont mises d'accord sur les contrats **d'abord** (« contract-first »), ce qui permet de travailler en parallèle.

| Contrat | Fichier | Style | Ce qu'il décrit |
|---|---|---|---|
| SOAP | `contracts/ehr/ehr.wsdl` + `ehr.xsd` | WSDL + XSD | 4 opérations, types, 2 SOAP Faults |
| REST | `contracts/portal.openapi.yaml` | OpenAPI 3 | chemins, paramètres, codes, schémas, exemples |
| GraphQL | `contracts/dashboard.graphql` | SDL | types, requêtes, filtres, subscription |
| gRPC | `contracts/telemetry.proto` | Protobuf | RPC, messages, flux |
| Orchestrateur | `contracts/workflow-api.md` | texte | routes REST + flux SSE |
| Transverse | `contracts/conventions.md` | texte | identifiants, JWT, erreurs, ports, matrice d'accès |

**Pourquoi c'est utile** : le contrat est la source de vérité, il est **vérifiable** par des outils, et on peut **générer du code** à partir de lui.

- **WSDL → code Java** : le plugin `cxf-codegen` génère les classes (`EhrPortType`, requêtes, réponses, faults) à la compilation. On n'écrit que l'implémentation.
- **.proto → code** : `protobuf-maven-plugin` (Java) et `grpc_tools.protoc` (Python) génèrent messages et stubs.
- **GraphQL** : le schéma servi est **le fichier du contrat lui-même** (copié dans l'image Docker) ; impossible qu'il diverge.
- **OpenAPI** : validé par **Spectral** ; sert aussi à Swagger UI.
- **WSDL/XSD et exemples** : validés par `xmllint`.

**Les 4 styles, en une phrase chacun**

| Style | Quand l'utiliser | Dans Nabd |
|---|---|---|
| SOAP | échanges formels, contrat strict, erreurs typées (Faults) | droits CNAM, feuilles de soins |
| REST | ressources simples, cacheable, navigateur | rendez-vous, ordonnances, ambulances |
| GraphQL | une vue qui agrège plusieurs sources, le client choisit ses champs, temps réel (subscription) | fiche patient du médecin, alertes en direct |
| gRPC | gros débit, flux continus, typage fort, interne | capteurs → télémétrie, abonnement aux alertes |

### 3.3 Conventions communes (`contracts/conventions.md`)

- **Identifiants** : `PAT-000123`, `APT-2026-000451`, `SLOT-AAAAMMJJ-HHMM-DOC-001`, `DSP-…` (envoi d'ambulance), `AMB-03`, `DOC-001`, UUID pour alertes et corrélation.
- **`X-Correlation-Id`** : généré par la première brique qui reçoit la requête, repris dans les logs (MDC), renvoyé dans la réponse, propagé à tous les appels sortants (en gRPC : métadonnée `x-correlation-id`). Permet de suivre une requête à travers tous les services.
- **Format d'erreur unique** : `{ code, message, correlationId }` avec des codes (`REQUETE_INVALIDE` 400, `NON_AUTHENTIFIE` 401, `ACCES_REFUSE` 403, `RESSOURCE_INTROUVABLE` 404, `CRENEAU_INDISPONIBLE` 409, `SERVICE_INDISPONIBLE` 503, `TROP_DE_REQUETES` 429…).
- **Jeu de données unique** : 20 patients `PAT-000001..20` (`contracts/seed/patients.json`), identiques dans toutes les bases et dans le simulateur. Cas d'erreur volontaires : `PAT-000010` et `PAT-000020` ont des droits expirés ; un identifiant inconnu donne `UnknownPatientFault`.

### 3.4 Sécurité

| Mécanisme | Où | Idée |
|---|---|---|
| **JWT HS256** | `gateway` | à la connexion, la gateway émet un jeton (`sub`, `role`, `patientId`, expiration 8 h). Elle seule le vérifie. |
| **Rôles** (matrice d'accès) | `gateway/AccessRules` | PATIENT / MEDECIN / ADMIN ; un patient n'accède qu'à ses données. |
| **Défense en profondeur** | `rest-portal/web/AccessControl` | le REST revérifie qu'un patient ne lit que ses ressources. |
| **En-têtes de confiance** | gateway → services | `X-User-Role`, `X-Patient-Id` : la gateway les écrase, le client ne peut pas les forger. |
| **WS-Security UsernameToken** | `soap-ehr` (serveur), `gateway` et `orchestrator` (clients) | mot de passe **haché** (`Base64(SHA-1(nonce + created + mot de passe))`), nonce, date valable 5 min, **rejeu refusé**. |
| **Limitation de débit** | `gateway/RateLimitFilter` | 429 + `Retry-After` si trop de requêtes. |
| **CORS** | `gateway/CorsConfig` | le navigateur est autorisé à appeler l'API. |
| **Journal d'audit** | `gateway` | connexions réussies/refusées tracées. |

Limites assumées : pas de TLS, un seul compte de service SOAP, services internes sans JWT (réseau Docker), mot de passe de démo commun.

### 3.5 Résilience (le cœur de la partie B)

| Technique | Définition | Où |
|---|---|---|
| **Retry** (reprises) | réessayer N fois un appel qui échoue | `orchestrator` (Resilience4j) |
| **Circuit breaker** | après trop d'échecs, on arrête d'appeler un service en panne un moment | un par dépendance : SOAP, REST, GraphQL |
| **Repli / mode dégradé** | un plan B quand le service reste indisponible | chaque étape de l'intervention |
| **Saga / compensation** | défaire ce qui a été fait si l'ensemble échoue | `POST /interventions/{id}/cancel` annule le rendez-vous d'urgence |
| **Idempotence** | rejouer la même demande ne change pas le résultat | alerte unique par `alertId` ; `POST /emergency/dispatch` rejouable |
| **Tâches différées** | mettre en file ce qui n'a pas pu se faire et le rejouer plus tard | `DeferredScheduler` rejoue droits et fiches |
| **Timeouts courts** | un service lent est traité comme une panne | `clients/Http` |
| **Cache DNS court (5 s)** | un conteneur recréé change d'IP : on ne garde pas l'ancienne | `gateway`, `graphql-dashboard`, `orchestrator` |

### 3.6 Temps réel

| Technologie | Sens | Utilisation |
|---|---|---|
| **gRPC client-streaming** | simulateur → `grpc-telemetry` | `StreamVitals` |
| **gRPC server-streaming** | `grpc-telemetry` → `orchestrator` et `graphql-dashboard` | `SubscribeAlerts` |
| **GraphQL subscription** (WebSocket) | `graphql-dashboard` → navigateur | `alertCreated` (page Alertes) |
| **SSE** (Server-Sent Events) | `orchestrator` → navigateur | étapes des interventions en direct |

### 3.7 Le score NEWS2

Score clinique standard (National Early Warning Score 2) : chaque constante (fréquence respiratoire, SpO2, tension systolique, pouls, conscience, température, oxygène) reçoit une note de 0 à 3 ; la somme donne un score. Dans Nabd : **total ≥ 7 critique, 5-6 élevé, un seul paramètre à 3 moyen**, plus des **seuils absolus** (SpO2 < 90, pouls > 140 ou < 40, tension < 85) et une **tendance** (hausse d'au moins 2 points sur les 5 dernières mesures).

### 3.8 Les tests

| Niveau | Outil | Ce qu'on prouve | Nombre |
|---|---|---|---|
| **Unitaires Java** | JUnit 5 (+ H2 en mémoire mode PostgreSQL, faux serveurs HTTP) | la logique de chaque service isolée | 131 : soap-ehr 13, rest-portal 17, gateway 24, grpc-telemetry 29, graphql-dashboard 10, orchestrator 38 |
| **Unitaires Python** | pytest, unittest | score de risque, résumé, API, scénarios du simulateur | 30 : ai-triage 20, sensor-simulator 10 |
| **Bout en bout A** | `tools/smoke-test-a.sh` (curl + jq) | sécurité, rôles, REST, FHIR, SOAP, WS-Security, urgences, agenda, erreurs | 80 |
| **Bout en bout chaîne d'urgence** | `tools/smoke-test-b.sh` | capteurs → alerte → 4 étapes → fiche, idempotence, SSE, métriques | 31 |
| **Résilience (chaos)** | `tools/chaos-demo.sh` | on **coupe réellement** SOAP, GraphQL, IA puis REST pendant une intervention | 20 |
| **WS-Security rejeu** | `tools/test-wss-replay.py` | un en-tête rejoué est refusé | |
| **Contrats** | Spectral (OpenAPI), xmllint (WSDL/XSD/exemples) | les contrats sont valides | 0 erreur |
| **CI** | GitHub Actions (`.github/workflows/ci.yml`) | à chaque push : tests de tous les services, build du client, contrats, `docker compose config` | |

Idées de tests à savoir citer : un test par ligne du barème NEWS2 avec cas limites ; faux serveur pour distinguer « résultat métier » et « panne » ; test de non-régression du bug `Upgrade: h2c` (client HTTP refusé par le service IA) ; test d'idempotence (même alerte, même intervention).

**Bugs réels trouvés par les tests (bonne histoire à raconter)** : CORS absent sur la route de connexion (visible seulement dans le navigateur) ; 500 au lieu de 503 quand un service est arrêté ; client HTTP de l'orchestrateur refusé par le service IA (en-tête `Upgrade: h2c`) masqué par le repli ; cache DNS de la gateway qui renvoyait 503 pendant 10 minutes après recréation d'un conteneur.

### 3.9 Observabilité

Chaque service expose `/actuator/health` et `/actuator/prometheus` (Micrometer). **Prometheus** collecte (`infra/prometheus/prometheus.yml`), **Grafana** affiche le tableau « Nabd - services » (disponibilité, requêtes, erreurs 5xx, latence p95, mémoire). Profil Docker `observability`. Le `correlation-id` est dans tous les logs.

---

## 4. Partie de Malek (A) : fichier par fichier

### 4.1 `services/soap-ehr` : service SOAP (port 8081, base `ehr_db`)

Rôle : **dossier assuré et droits CNAM**. Contrat : `ehr.wsdl`/`ehr.xsd`. Les classes SOAP sont **générées** depuis le WSDL.

| Fichier | Idée principale |
|---|---|
| `EhrApplication` | point d'entrée Spring Boot |
| `EhrServiceImpl` | **implémente les 4 opérations** : `checkCoverage` (droits ouverts ? acte connu ? taux 50/80 %), `submitClaim` (calcule le remboursé = montant × taux, crée une feuille `FS-AAAA-NNNNNN`, statut EMISE ou REJETEE si acte inconnu), `getCareHistory` (actes émis du plus récent au plus ancien), `compareBenefits` (différences entre deux prises en charge). Lève `UnknownPatientFault` ou `CoverageExpiredFault`. |
| `WsConfig` | publie le service sur `/ws/ehr` et branche l'intercepteur **WSS4J** (UsernameToken haché, nonce, rejeu refusé) si un mot de passe est configuré. |
| `CorrelationIdFilter` | reprend/génère `X-Correlation-Id`, le met dans les logs. |
| `schema.sql`, `data.sql`, `data-patients.sql` | tables `patient` (taux, fin de droits), `acte_nomenclature`, `feuille_soins`, `prise_en_charge` ; nomenclature fictive ; 20 patients. |
| `application.yml` | port, base, utilisateur de service WS-Security. |
| tests `EhrServiceImplTest` (H2 en mémoire avec le vrai `schema.sql`), `WsSecurityDigestTest` (vecteur de test du haché) | logique métier, faults, calcul des remboursements, algorithme du digest. |

Questions probables : *pourquoi SOAP ici ?* (contrat strict, erreurs typées, échange formel avec un assureur) ; *qu'est-ce qu'un SOAP Fault ?* (erreur typée déclarée dans le WSDL) ; *comment le mot de passe est protégé ?* (haché avec nonce+date, jamais en clair, rejeu refusé).

### 4.2 `services/rest-portal` : service REST (port 8082, base `portal_db`)

Rôle : **portail patient**. Contrat : `portal.openapi.yaml` (Swagger UI : `/swagger-ui.html`).

| Fichier | Idée principale |
|---|---|
| `PortalApplication` | point d'entrée. |
| `Dtos` | **les objets échangés** (records Java) conformes à l'OpenAPI : `Appointment`, `Slot`, `Patient`, `AgendaEntry`, `EmergencyRequest`… avec validations (`@Pattern PAT-…`, latitude/longitude bornées). |
| `OpenApiConfig` | configure Swagger UI (le contrat de référence reste le YAML). |
| `controller/AppointmentController` | `GET /slots`, CRUD `/appointments`, **`GET /agenda`** (consultations d'un médecin, interdit aux patients), **`POST /appointments/{id}/complete`** (le médecin termine une consultation). |
| `controller/PatientController` | liste/lecture/modification des assurés, ordonnances d'un assuré. |
| `controller/EmergencyController` | `GET /emergency/ambulances`, `POST /emergency/dispatch` (envoi d'urgence). |
| `controller/FhirController` | vue **FHIR R4 en lecture seule** (Patient, Appointment, MedicationRequest) : montre l'interopérabilité santé. |
| `service/AppointmentService` | réservation (transaction), annulation, modification, génération du **lien de visio Jitsi** (hash SHA-256 de l'id), `doctorAgenda`, `completeAppointment` et passage **automatique à TERMINE** après l'heure de fin (planificateur toutes les 60 s et à chaque lecture). |
| `service/SlotSeeder` | au démarrage, crée 14 jours de créneaux (30 min) + 2 créneaux d'urgence par jour et par médecin ; **idempotent** (ids déterministes). |
| `service/EmergencyService` | **envoi d'urgence** : choisit l'ambulance disponible la plus proche (**haversine**), calcule l'ETA, marque l'ambulance occupée ; **idempotent** par `alertId` (verrou sur l'alerte) ; si plus d'ambulance, **bascule sur un créneau d'urgence** ; libère les ambulances à ETA + 10 min. |
| `service/PatientRepository` | accès JDBC aux patients et ordonnances. |
| `web/AccessControl` | règle « un patient ne lit que ses données » (défense en profondeur). |
| `web/ApiException`, `GlobalExceptionHandler` | **toutes** les erreurs au format `{code, message, correlationId}`. |
| `web/CorrelationIdFilter` | corrélation. |
| `schema.sql`, `data*.sql` | tables patient, creneau, rendez_vous, ordonnance, medicament, ambulance, dispatch. |
| tests `ServiceLogicTest`, `AccessAndValidationTest` | logique pure (sans base), accès par rôle, validation des DTO, agenda refusé au patient. |

Questions probables : *qu'est-ce que l'idempotence de la dispatch ?* (le même `alertId` renvoie le même `dispatchId`, car l'orchestrateur réessaie) ; *comment on choisit l'ambulance ?* (distance à vol d'oiseau haversine, domicile simulé) ; *différence entre le contrat et l'implémentation ?* (YAML = vérité, `Dtos` = copie conforme, Swagger UI = rendu).

### 4.3 `services/gateway` : API Gateway (port 8080)

Rôle : **seul point d'entrée public**. Spring Cloud Gateway (réactif, WebFlux).

| Fichier | Idée principale |
|---|---|
| `GatewayApplication` | démarrage ; **cache DNS 5 s** + résolveur JDK (conteneurs recréés = nouvelle IP). |
| `application.yml` | **table de routage** : `/api/portal`, `/api/ehr` (+ filtre `SoapSecurity`), `/api/dashboard` (+ WebSocket), `/api/orchestrator` ; comptes de démo ; paramètres JWT. |
| `AuthController` | `POST /api/auth/login` → JWT. |
| `JwtService` | émission et vérification HS256. |
| `AuthorizationFilter` | pour chaque requête : vérifie le jeton, applique la matrice, remplace les en-têtes `X-User-*`. |
| `AccessRules` | **la matrice** des routes × rôles (+ « le patient n'accède qu'à son id »). |
| `RateLimitFilter` | limitation de débit en mémoire (429). |
| `CorsConfig` | CORS (filtre global, couvre aussi le login). |
| `CorrelationIdFilter` | génère/propage `X-Correlation-Id`. |
| `SoapSecurityGatewayFilterFactory` + `SoapSecurityInjector` + `WsSecurityHeader` | **ajoute l'en-tête WS-Security** aux appels SOAP des utilisateurs authentifiés (il remplace celui du client). |
| `ApiErrors`, `GatewayErrorHandler` | erreurs de routage (503 service arrêté, 504 lent, 404) au format commun. |
| `AppProperties` | configuration `app.*`. |
| tests `GatewaySecurityTest` (matrice, JWT, limites), `SoapSecurityInjectorTest` (même vecteur que le serveur) | règles d'accès, digest. |

Questions probables : *pourquoi une gateway ?* (un seul endroit pour authentifier, limiter, tracer, router ; les services internes restent simples) ; *où est vérifié le JWT ?* (uniquement ici).

### 4.4 `web-client` : client web React + Vite (port 3000, servi par nginx)

| Fichier | Idée principale |
|---|---|
| `main.jsx` | monte React et le routeur. |
| `App.jsx` | **menu par rôle**, routes protégées (`Protected roles=…`), layout à barre latérale. |
| `auth.jsx` | session (jeton en `sessionStorage`), login/logout. |
| `api.js` | **client HTTP unique** : tout passe par la gateway ; ajoute le jeton ; flux SSE (`streamEvents`) ; GraphQL ; WebSocket `graphql-transport-ws`. |
| `ui.jsx` | composants communs : `useFetch`, icônes, `Stat`, `Badge`, `Sparkline`, `Empty`, formats de date. |
| `charts.jsx` | graphiques SVG sans dépendance : anneau, barres, histogramme. |
| `styles.css` | thème (variables, mode sombre, responsive). |
| `pages/Login` | connexion. |
| `pages/Accueil` | tableau de bord différent selon le rôle (patient / médecin / admin). |
| `pages/RendezVous`, `Ordonnances`, `Droits`, `Profil` | espace patient (réservation, visio, droits CNAM via SOAP). |
| `pages/Agenda` | agenda du médecin : statut, bouton « Rejoindre la visio » et bouton « Terminer ». |
| `pages/Patients`, `FichePatient` | patientèle ; **fiche en une seule requête GraphQL** (constantes, alertes, traitement). |
| `pages/Alertes` | alertes **en direct** (subscription). |
| `pages/Interventions` | liste REST + mises à jour **SSE**. |
| `pages/Carte` | schéma SVG du Grand Tunis, ambulances, trajet animé. |
| `pages/Ambulances`, `Creneaux` | administration. |
| `pages/Statistiques` | graphiques : risque, alertes, interventions, ambulances. |

### 4.5 Socle et outils

| Fichier | Idée principale |
|---|---|
| `docker-compose.yml` | tous les services, healthchecks, profils `demo` et `observability`, réseau commun. |
| `infra/postgres/init.sql` | crée les bases `ehr_db`, `portal_db`, `telemetry_db`, `workflow_db`. |
| `infra/prometheus`, `infra/grafana` | observabilité. |
| `.github/workflows/ci.yml` | intégration continue. |
| `tools/smoke-test-a.sh`, `smoke-test-b.sh`, `chaos-demo.sh`, `reset-demo.sh`, `test-wss-replay.py` | tests de bout en bout et remise à zéro de la démo. |
| `contracts/seed/*` | jeu de 20 patients et générateurs SQL. |

---

## 5. Partie de Nour (B) : fichier par fichier

### 5.1 `services/grpc-telemetry` : télémétrie gRPC (port 9090, HTTP de gestion 9092, base `telemetry_db`)

Contrat : `telemetry.proto`. Service `Telemetry` : `StreamVitals` (flux client → bilan), `SubscribeAlerts` (flux serveur), `GetLatestVitals`, `ListVitals`, `ListAlerts`.

| Fichier | Idée principale |
|---|---|
| `TelemetryApplication` | démarrage. |
| `GrpcServerLifecycle` | démarre le serveur gRPC avec Spring, ajoute **réflexion** (grpcurl) et **health check** gRPC. |
| `TelemetryGrpcService` | **implémente le contrat** : traduit chaque RPC en appel à `TelemetryService`. |
| `TelemetryService` | **traitement d'une mesure** : validation → score NEWS2 → stockage → décision d'alerte → **dédoublonnage** (une seule alerte ouverte par patient, nouvelle seulement si la gravité monte) → diffusion ; **fermeture automatique** après plusieurs mesures normales. |
| `News2` | **le barème NEWS2** : une fonction par paramètre (FR, SpO2, PAS, pouls, température, conscience, oxygène) → total + paramètre max. |
| `AlertPolicy` | **règles de décision** (fonction pure) : seuils absolus critiques, total ≥ 7 / 5-6, paramètre à 3, chute ≥ élevée, **tendance** (+2 sur 5 mesures). |
| `AlertBus` | **bus d'alertes** en mémoire : les abonnés de `SubscribeAlerts` reçoivent chaque alerte (filtre patient et gravité minimale). |
| `TelemetryRepository` | JDBC : tables `vital_sample`, `alert`. |
| tests `News2AndPolicyTest` (un test par ligne du barème + cas limites), `TelemetryServiceTest` (chaîne complète sur H2) | exactitude médicale et dédoublonnage. |

### 5.2 `services/graphql-dashboard` : tableau médical GraphQL (port 8083)

Contrat : `dashboard.graphql` (servi tel quel). Requêtes `patients(filtre)`, `patient(id)`, `alerts(...)`, subscription `alertCreated(minSeverity)`.

| Fichier | Idée principale |
|---|---|
| `DashboardApplication` | démarrage + cache DNS court. |
| `DashboardController` | **résolveurs** : `patient` assemble en **une requête** le profil (REST), les constantes et alertes (gRPC), les ordonnances (REST) ; chaque champ est un résolveur indépendant. |
| `PatientsClient` | client REST (profil, ordonnances) avec correlation-id. |
| `TelemetryClient` | client **gRPC** (délai maximal, `x-correlation-id`). |
| `AlertStream` | transforme le flux gRPC d'alertes en `Flux` GraphQL (subscription), avec **reconnexion automatique toutes les 3 s**. |
| `Mappers` | messages gRPC → objets GraphQL (mêmes noms de champs que le contrat). |
| `DashboardErrorResolver` | **erreurs partielles ciblées** : si le REST tombe, les constantes restent affichées et seule l'ordonnance échoue (`DataFetcherResult`). |
| `CorrelationInterceptor` | corrélation dans le contexte GraphQL. |
| tests `DashboardGraphQlTest` (schéma du contrat + faux clients), `MappersTest` | requête unique, erreur partielle, patient inconnu = null. |

Question probable : *pourquoi GraphQL pour le médecin ?* (une seule requête pour une vue qui agrège 3 sources ; le client choisit ses champs ; subscription pour le direct).

### 5.3 `services/orchestrator` : orchestrateur d'urgence (port 8085, base `workflow_db`)

Contrat : `workflow-api.md` (routes `/interventions`, SSE, `/journal`, `/cancel`).

| Fichier | Idée principale |
|---|---|
| `OrchestratorApplication`, `OrchestratorConfig`, `OrchestratorProperties` | démarrage, exécuteur multi-threads (une intervention par thread), adresses/délais/reprises. |
| `AlertListener` | **s'abonne** au flux gRPC `SubscribeAlerts` (reconnexion 3 s) et déclenche une intervention pour chaque alerte **CRITIQUE**. |
| `InterventionEngine` | **le cœur** : `start` (idempotent), puis les 4 étapes avec reprises, disjoncteurs et replis ; `fallback` (créneau d'urgence + alerte administrateur) ; `buildFiche` (fiche enrichie + résumé IA, repli local si le service IA est absent) ; `processDue` (rejeu des tâches différées) ; compensation. |
| `Ports` | **les 4 interfaces (ports)** : `EhrPort`, `PortalPort`, `RecordPort`, `TriagePort` (+ exceptions `RefusedException` = résultat métier, `ServiceUnavailableException` = panne). Permet de tester sans réseau. |
| `clients/SoapEhrClient` | appelle le SOAP avec **WS-Security** ; sépare **fault métier** (résultat) et **panne**. |
| `clients/RestPortalClient` | dispatch d'ambulance, créneaux d'urgence, annulation. |
| `clients/GraphQlDossierClient` | requête GraphQL de la fiche. |
| `clients/AiTriageClient` | appelle le service IA. |
| `clients/WsSecurityHeader`, `Http` | en-tête de sécurité ; client HTTP à délais courts (HTTP/1.1 forcé). |
| `InterventionRepository` | JDBC : tables `workflow`, `workflow_step`, `step_log` (journal), `pending_task` (tâches différées). |
| `EventHub` | **diffuse en SSE** chaque changement d'étape. |
| `DeferredScheduler` | tâche planifiée qui rejoue droits et fiches en attente. |
| `Model`, `HomeLocation` | objets du contrat ; domicile **simulé** (stable par patient, Grand Tunis). |
| `web/InterventionController`, `WebSupport` | routes REST + SSE ; erreurs au format commun. |
| tests `InterventionEngineTest` (idempotence, replis, rejeu, compensation, disjoncteurs), `ClientsTest` (faux serveur HTTP : fault vs panne) | comportement sous panne. |

Tableau de comportement à connaître :

| Service coupé | Étape | Comportement | Au retour |
|---|---|---|---|
| SOAP | 2 | 3 essais, disjoncteur, étape `DEGRADED`, les secours partent | rejeu automatique, `SUCCEEDED` |
| REST | 3 | 3 essais, repli créneau d'urgence + **alerte responsable** ; REST totalement arrêté : `FAILED` + alerte | fiche en attente rejouée |
| GraphQL | 4 | `DEGRADED`, fiche mise en file | rejeu |
| IA | 4 | résumé local (`source: template-orchestrateur`), `SUCCEEDED` | rien |
| Télémétrie | 1 | les abonnés se reconnectent toutes les 3 s | reprise |

### 5.4 `services/ai-triage` : service IA (FastAPI, port 8086)

| Fichier | Idée principale |
|---|---|
| `app/main.py` | `POST /triage` (fiche → score + niveau + résumé), `/health`, `/metrics`, corrélation. |
| `app/scoring.py` | **score de risque déterministe 0-100** : NEWS2, gravité, âge, pathologie à risque, niveau du dossier, oxygène, conscience, alertes multiples → niveau FAIBLE/MOYENNE/ELEVEE/CRITIQUE ; **liste les facteurs** (explicable au médecin). |
| `app/summary.py` | résumé : **LLM si une clé `ANTHROPIC_API_KEY` existe, sinon modèle de phrases** ; champ `source` = `llm` ou `modele-de-phrases`. |
| `tests/test_triage.py` | score déterministe, repli, API (20 tests). |

Point à assumer : le chemin LLM est codé et testé avec un faux serveur, **pas avec le vrai service** ; activer le LLM envoie la fiche à un service externe (données de test uniquement).

### 5.5 `tools/sensor-simulator` : simulateur de capteurs

| Fichier | Idée principale |
|---|---|
| `scenarios.py` | **scénarios reproductibles** (graine fixe) : `normal`, `crise_cardiaque`, `detresse_respiratoire`, `chute` ; pur Python, sans gRPC. |
| `simulate.py` | ouvre le **flux gRPC** `StreamVitals` et envoie les mesures (vitesse accélérable). |
| `gen_stubs.sh` | génère les stubs Python depuis `telemetry.proto`. |
| `test_scenarios.py` | vérifie chaque trajectoire. |

---

## 6. Questions-réponses probables

**Pourquoi autant de technologies (SOAP, REST, GraphQL, gRPC) ?** Chaque besoin a sa technologie idéale ; le projet montre le bon outil au bon endroit, et leur intégration.

**C'est quoi « contract-first » ?** On écrit le contrat avant le code ; il sert de source de vérité, de documentation et de base de génération de code. Les deux équipes ont travaillé en parallèle grâce à lui.

**Comment garantit-on que le code respecte le contrat ?** Génération de code (WSDL, proto), schéma GraphQL servi tel quel, validation Spectral/xmllint, tests de bout en bout à travers la gateway.

**Que se passe-t-il si le service d'assurance tombe pendant une urgence ?** 3 essais, disjoncteur, étape en mode dégradé, **l'ambulance part quand même**, la vérification est rejouée plus tard.

**Pourquoi un SOAP Fault « droits expirés » n'est pas une panne ?** C'est une réponse valide du service ; l'étape réussit avec un détail, la facturation sera régularisée. Seule l'indisponibilité déclenche le mode dégradé.

**Qu'est-ce que l'idempotence et où l'utilise-t-on ?** Rejouer une demande ne change pas le résultat : alerte unique (clé unique en base), dispatch d'ambulance rejouable, création de créneaux au démarrage.

**Qu'est-ce que le NEWS2 ?** Score clinique d'alerte précoce ; ici avec seuils absolus et tendance.

**Comment le temps réel arrive-t-il au navigateur ?** Subscription GraphQL (WebSocket) pour les alertes, SSE pour les étapes d'intervention.

**Pourquoi le navigateur ne parle-t-il pas gRPC ?** gRPC n'est pas natif du navigateur ; la gateway ne route que HTTP et WebSocket.

**Comment protège-t-on le SOAP ?** WS-Security UsernameToken (mot de passe haché, nonce, date, rejeu refusé) ajouté par la gateway et l'orchestrateur ; le navigateur ne détient aucun secret.

**Qu'avez-vous testé en pratique ?** 131 tests unitaires Java, 30 Python, 80 + 31 + 20 vérifications de bout en bout dont une coupure réelle de services.

**Limites ?** Pas de TLS, un seul compte de service SOAP, services internes sans JWT, carte sans vrai GPS, LLM non testé avec le vrai service, domicile du patient simulé, pas de rappel d'ambulance, limitation de débit en mémoire (une instance), montée en charge non mesurée.

**Qu'avez-vous amélioré ensuite (innovations) ?** WS-Security, vue FHIR, téléconsultation Jitsi, carte des ambulances, observabilité, agenda du médecin, page Statistiques, CI.

---

## 7. Chiffres et ports à connaître

| Composant | Port | Base |
|---|---|---|
| `web-client` | 3000 | |
| `gateway` | 8080 | |
| `soap-ehr` (SOAP) | 8081 (`/ws/ehr?wsdl`) | `ehr_db` |
| `rest-portal` (REST) | 8082 (`/swagger-ui.html`) | `portal_db` |
| `graphql-dashboard` (GraphQL) | 8083 | |
| `orchestrator` | 8085 | `workflow_db` |
| `ai-triage` | 8086 | |
| `grpc-telemetry` (gRPC) | 9090 (HTTP 9092) | `telemetry_db` |
| Prometheus / Grafana | 9091 / 3001 | |

Lancer : `cp .env.example .env` puis `docker compose up -d --build` ; tests : `bash tools/smoke-test-a.sh`, `smoke-test-b.sh`, `chaos-demo.sh` ; remise à zéro de la démo : `bash tools/reset-demo.sh`.

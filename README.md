# Nabd

Projet SOC (Service Oriented Computing) réalisé en binôme : une plateforme de santé connectée reposant sur une architecture orientée services (SOAP, REST, GraphQL, gRPC, orchestration d'un workflow d'urgence et triage par IA).

## Services

| Service | Rôle | Port | Partie | État |
|---|---|---|---|---|
| `passerelle` | Passerelle d'entrée : JWT, rôles, correlation-id, CORS, limitation de débit | 8080 | A | livré |
| `registre` | Dossier médical électronique et facturation CNAM (SOAP) | 8081 | A | livré |
| `guichet` | Portail patient : rendez-vous, ordonnances, ambulances, urgences (REST) | 8082 | A | livré |
| `vigie` | Tableau de bord médecin (GraphQL, subscription) | 8083 | B | livré |
| `veille` | Télémétrie, score NEWS2 et alertes (gRPC) | 9090 | B | livré |
| `regulation` | Workflow d'urgence : saga, reprises, mode dégradé, SSE | 8085 | B | livré |
| `triage` | Score de risque et résumé de la fiche (IA avec repli) | 8086 | B | livré |
| `facade` | Interface web (React) | 3000 | A | livré |

Documents :

- [`docs/RAPPORT_FINAL.md`](docs/RAPPORT_FINAL.md) : bilan du projet (choix, innovations, tests, limites).
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) : architecture, workflow d'urgence et comportement en cas de panne (schémas).
- [`docs/DEMO.md`](docs/DEMO.md) : scénario de démonstration de 5 minutes.
- [`docs/RAPPORT_PERSONNE_B.md`](docs/RAPPORT_PERSONNE_B.md) : rapport de passation à la personne B (état avant l'implémentation de la partie 2).
- [`contracts/conventions.md`](contracts/conventions.md) : identifiants, JWT, erreurs, jeu de données, ports.
- [`contracts/`](contracts/) : `registre.wsdl`, `guichet.openapi.yaml` (A), `vigie.graphql`, `regulation-api.md`, `veille.proto` (B).
- [`tools/capteurs/`](tools/capteurs/README.md) : simulateur de capteurs (4 scénarios reproductibles).
- [`tools/b-stubs/`](tools/b-stubs/README.md) : stubs du GraphQL et de l'orchestrateur, pour développer le client sans la chaîne complète (`docker-compose.stubs.yml`).

## Structure

```
contracts/                    Contrats d'interface (WSDL, OpenAPI, conventions, jeu de données)
docs/                         Rapports et documentation
infra/postgres/               Initialisation PostgreSQL (une base par service)
services/                     Un dossier par service
tools/                        Simulateur de capteurs, stubs, tests de bout en bout et de panne
facade/                       Client web React
```

## Démarrage

```bash
cp .env.example .env     # puis renseigner POSTGRES_PASSWORD, JWT_SECRET, DEMO_PASSWORD et EHR_SERVICE_PASSWORD
docker compose up -d --build
```

Le premier démarrage compile les services Java dans Docker (plusieurs minutes). Ensuite :

- Client web : <http://localhost:3000>
- Gateway : <http://localhost:8080>
- Swagger UI du portail REST : <http://localhost:8082/swagger-ui.html>
- WSDL du service SOAP : <http://localhost:8081/ws/registre?wsdl> (les appels SOAP exigent un en-tête WS-Security : passer par la Gateway, qui l'ajoute)

Comptes de démonstration (mot de passe : `DEMO_PASSWORD` du fichier `.env`) : `patient1` (PAT-000002), `patient2` (PAT-000004), `medecin`, `admin`.

## Observabilité (profil `observability`)

```bash
docker compose --profile observability up -d     # Prometheus : http://localhost:9091 · Grafana : http://localhost:3001
```

Grafana (compte `admin`, mot de passe `GRAFANA_PASSWORD` du `.env`) charge automatiquement le tableau « Nabd - services » : disponibilité, requêtes par seconde, erreurs 5xx, latence p95, refus 4xx, mémoire JVM. Le `correlation-id` est dans les logs de chaque service.

## Tester

```bash
bash tools/smoke-test-a.sh     # sécurité, REST, FHIR, SOAP, urgences, à travers la Gateway
bash tools/smoke-test-b.sh     # chaîne d'urgence : capteurs -> alerte -> 4 étapes -> fiche chez le médecin
bash tools/chaos-demo.sh       # coupe le SOAP, le GraphQL, l'IA puis le REST pendant une intervention
```

Démonstration : `bash tools/reset-demo.sh` puis voir [`docs/DEMO.md`](docs/DEMO.md).

Intégration continue : `.github/workflows/ci.yml` (tests de tous les services, build du client, contrats, docker-compose).

Tests unitaires (JUnit, dans Docker, sans installer Maven) :

```bash
docker run --rm -v "$PWD:/repo" -v sh-m2cache:/root/.m2 -w /repo/services/guichet maven:3.9-eclipse-temurin-17 mvn -B test
```

(remplacer `guichet` par `passerelle` ou `registre`).

## Glossaire des noms

Le projet s'appelle **Nabd** (« pouls » en arabe). Chaque composant porte un nom français qui dit son rôle.

| Nom | Rôle | Technologie |
|---|---|---|
| `passerelle` | porte d'entrée : JWT, rôles, limitation de débit | Spring Cloud Gateway |
| `registre` | registre des assurés et droits CNAM | SOAP |
| `guichet` | guichet du patient : rendez-vous, ordonnances, secours, agenda du médecin | REST |
| `vigie` | tableau de vigie du médecin | GraphQL |
| `veille` | veille des constantes vitales, score NEWS2 | gRPC |
| `regulation` | régulation des urgences (comme un centre 15) | orchestrateur |
| `triage` | triage du risque et résumé de la fiche | service IA |
| `capteurs` | capteurs virtuels | simulateur |
| `facade` | façade web | React |

Opérations principales : `controlerAffiliation`, `soumettreRemboursement`, `lireHistoriqueSoins`, `evaluerGaranties` (SOAP) ;
`patientsSuivis`, `dossierClinique`, `alerteDeclenchee` (GraphQL) ; `TransmettreReleves`, `SurveillerAlertes` (gRPC) ;
`/agenda`, `/disponibilites`, `/secours/mobilisation` (REST).

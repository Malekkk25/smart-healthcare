# API de l'orchestrateur (port 8085)

Accès via la Gateway : `/api/regulation/**` (rôles MEDECIN, ADMIN).
Erreurs au format commun : `{ "code": "...", "message": "...", "correlationId": "..." }`.

## Routes

| Route | Rôle | Réponse |
|---|---|---|
| `GET /interventions?status=&patientId=&limit=` | liste des interventions | tableau de `Intervention` |
| `GET /interventions/{id}` | détail d'une intervention | `Intervention` (404 `WORKFLOW_INTROUVABLE`) |
| `GET /interventions/{id}/events` | SSE : un événement à chaque changement d'étape | `text/event-stream` |
| `GET /interventions/events` | SSE de toutes les interventions (page admin) | `text/event-stream` |
| `POST /interventions` | déclenchement manuel (tests) | `202` + `Intervention` |
| `GET /actuator/health` | santé | 200 |

Corps de `POST /interventions` : `{ "alertId": "<uuid>", "patientId": "PAT-000004" }`.
Si une intervention existe déjà pour cet `alertId` : `200` avec l'intervention existante.

## Intervention

```json
{
  "id": "e3b0c442-98fc-4c14-9afb-f4c8996fb924",
  "alertId": "7b0f6c6e-3c1d-4a53-9a8e-0e6c1f1d2b44",
  "patientId": "PAT-000004",
  "correlationId": "3f6c1d5e-8a47-4b8e-9c0a-2d7f4a1b9e63",
  "status": "DEGRADED",
  "startedAt": "2026-11-25T09:00:00Z",
  "endedAt": "2026-11-25T09:00:04Z",
  "adminAlert": null,
  "steps": [
    { "name": "DETECTION", "status": "SUCCEEDED", "attempts": 1, "detail": "NEWS2 = 8" },
    { "name": "AFFILIATION", "status": "DEGRADED", "attempts": 3, "detail": "SOAP indisponible : vérification différée" },
    { "name": "MOBILISATION", "status": "SUCCEEDED", "attempts": 1, "detail": "AMB-03, ETA 7 min" },
    { "name": "BILAN_MEDECIN", "status": "SUCCEEDED", "attempts": 1, "detail": "fiche envoyée au médecin" }
  ]
}
```

Statuts du workflow : `RUNNING`, `COMPLETED`, `DEGRADED`, `FAILED`.
Statuts d'étape : `PENDING`, `RUNNING`, `SUCCEEDED`, `DEGRADED` (repli utilisé), `FAILED`.
Noms d'étape : `DETECTION`, `AFFILIATION`, `MOBILISATION`, `BILAN_MEDECIN`.
`adminAlert` : `null` ou texte expliquant pourquoi l'administrateur doit intervenir.

## Flux SSE

Chaque événement a un `event:` et un `data:` JSON.

| `event` | `data` |
|---|---|
| `INTERVENTION_LANCEE` | `Intervention` |
| `ETAPE_AVANCEE` | `{ "interventionId": "...", "step": { name, status, attempts, detail } }` |
| `ALERTE_RESPONSABLE` | `{ "interventionId": "...", "message": "..." }` |
| `INTERVENTION_TERMINEE` | `Intervention` |

```
event: ETAPE_AVANCEE
data: {"interventionId":"e3b0...","step":{"name":"AFFILIATION","status":"SUCCEEDED","attempts":1,"detail":"droits ouverts"}}
```

Un événement `: keepalive` (commentaire SSE) est envoyé toutes les 15 s.

## Ajouts compatibles (implémentation de l'orchestrateur)

Ces ajouts ne changent rien aux champs et routes ci-dessus ; un client qui les ignore continue de fonctionner.

**Champs facultatifs de `Intervention`** : `severity`, `news2Score`, `reason` (l'alerte d'origine), `dispatchId`,
`ambulanceId`, `etaMinutes`, `appointmentId` (résultat de l'étape 3 ; `appointmentId` = créneau d'urgence de repli) et
`latitude` et `longitude` (domicile du patient, **simulé** : le jeu de données n'a pas d'adresse) et
`dossier` (la fiche d'intervention, `null` tant qu'elle n'est pas prête) :

```json
"dossier": {
  "alerte":       { "alertId": "...", "severity": "CRITIQUE", "news2Score": 9, "reason": "..." },
  "intervention": { "dispatchId": "DSP-2026-000087", "ambulanceId": "AMB-03", "etaMinutes": 7, "appointmentId": null, "adminAlert": null },
  "patient":      { "id": "PAT-000004", "nom": "Bouzid", "dernierReleve": { }, "alerts": [ ], "treatment": { } },
  "triage":       { "riskScore": 92, "riskLevel": "CRITIQUE", "summary": "...", "source": "llm | modele-de-phrases | template-orchestrateur" }
}
```

**Routes supplémentaires**

| Route | Rôle |
|---|---|
| `GET /interventions/{id}/journal` | journal d'exécution : une ligne par changement d'état d'étape (`step`, `status`, `attempt`, `detail`, `at`) |
| `POST /interventions/{id}/cancel` | compensation (saga) : annule le rendez-vous d'urgence éventuel, abandonne les tâches différées, lève une alerte admin. Une ambulance déjà envoyée ne peut pas être rappelée (libération automatique à ETA + 10 min) |

**Comportement**
- Tâches différées : si le SOAP est en panne (étape 2) ou le GraphQL en panne (étape 4), l'étape passe en `DEGRADED`, puis
  est **rejouée automatiquement** (toutes les 15 s, 40 essais maximum). À la réussite, l'étape passe en `SUCCEEDED`
  (événement `ETAPE_AVANCEE`) et le statut global est recalculé (événement `INTERVENTION_TERMINEE`).
- Un SOAP Fault `AffiliationExpireeFault` ou `AssureInconnuFault` est un **résultat** : l'étape 2 réussit avec le détail
  « facturation à régulariser » et l'envoi des secours n'est jamais bloqué.
- Le déclenchement automatique a lieu pour toute alerte gRPC de gravité `CRITIQUE` ; une alerte déjà connue (`alertId`) ne relance rien.
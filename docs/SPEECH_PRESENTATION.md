# Discours de présentation : Nabd (10 minutes)

Répartition : **Nour commence**, puis vous alternez **toutes les 3 diapositives**.
Nour : 1 à 3, 7 à 9, 13 à 15, 19 à 21. Malek : 4 à 6, 10 à 12, 16 à 18.
Environ 1 250 mots au total, soit un rythme calme de 125 mots par minute.

---

## NOUR : diapositives 1 à 3 (1 min 50)

### Diapositive 1 : Titre (20 s)
Bonjour Madame, Monsieur. Je suis Nour Ben Taher, et voici mon collègue Malek Ayed. Nous vous présentons **Nabd**, une plateforme de santé connectée construite avec une architecture orientée services. Nous utilisons quatre technologies de communication : SOAP, REST, GraphQL et gRPC. Nous avons aussi ajouté deux innovations : une intelligence artificielle et la visioconférence.

### Diapositive 2 : Le projet en bref (40 s)
Le problème est simple : les données de santé sont dispersées, et quand un patient va mal, la réaction est lente et manuelle. Notre solution est un ensemble de sept services spécialisés. Chacun communique avec le protocole le mieux adapté à son besoin.
Le scénario phare est le suivant : un patient porte des capteurs. Si ses constantes se dégradent, une alerte se déclenche. Sans intervention humaine, le système vérifie ses droits, envoie une ambulance et prépare la fiche du médecin. Il y a trois rôles : patient, médecin et administrateur.

### Diapositive 3 : Architecture globale (50 s)
Voici l'architecture. À gauche, l'application web. Elle ne parle jamais directement aux services : elle passe par la **passerelle d'accès**. Derrière, on trouve le Dossier médical en SOAP, le Portail patient en REST, le Tableau de bord en GraphQL et l'Orchestrateur. À droite, le service de Télémesure en gRPC reçoit les mesures du simulateur de capteurs, et le service de Tri intelligent apporte l'IA.
Point important : chaque service a **sa propre base de données**, jamais partagée. Enfin, tout tourne dans des conteneurs Docker, et Prometheus et Grafana surveillent le fonctionnement.
Malek va maintenant vous expliquer le rôle de chaque service.

---

## MALEK : diapositives 4 à 6 (1 min 50)

### Diapositive 4 : Rôle de chaque service (30 s)
Merci Nour. Les noms dans le code sont en anglais, donc ce tableau donne leur sens. EHR veut dire *Electronic Health Record*, c'est le dossier médical électronique. Portal, c'est le portail. Télémétrie signifie mesures à distance, et triage veut dire tri par gravité. NEWS2 est un score d'alerte calculé à partir des constantes vitales, et JWT est un jeton qui prouve l'identité de l'utilisateur.

### Diapositive 5 : Passerelle d'accès (35 s)
La passerelle est le point d'entrée unique, sur Spring Cloud Gateway. Elle vérifie le jeton JWT, contrôle le rôle et limite le nombre de requêtes. Elle ajoute aussi un identifiant de suivi à chaque requête. Pour le SOAP, elle ajoute l'en-tête de sécurité, et un patient ne peut consulter que son propre dossier.

### Diapositive 6 : Dossier médical, SOAP (45 s)
Le premier service est le Dossier médical, en SOAP. Nous avons choisi l'approche **contract-first** : on écrit d'abord le contrat WSDL et le schéma XML. Ensuite l'outil `wsdl2java` génère le code Java, et nous écrivons seulement la logique métier dans `EhrServiceImpl`. Le service est publié avec Apache CXF, qui implémente JAX-WS. La sécurité utilise WS-Security avec un mot de passe haché. L'opération principale est `checkCoverage` : un patient a-t-il des droits ouverts, et quel est son taux de remboursement ?
Nour reprend avec le contrat XML et la séquence.

---

## NOUR : diapositives 7 à 9 (1 min 45)

### Diapositive 7 : Le contrat XML, XSD (25 s)
Le schéma XSD décrit la structure des messages. Il définit des types précis, par exemple un identifiant au format PAT-000123 et des codes d'acte. Il décrit aussi des erreurs typées : patient inconnu ou couverture expirée. C'est plus précis qu'une DTD.

### Diapositive 8 : Séquence SOAP (30 s)
Sur ce diagramme, le client envoie l'enveloppe SOAP. CXF vérifie la sécurité, puis transforme le XML en objet Java. Le service lit le dossier et les droits dans sa base. Au succès, on reçoit une réponse 200. En cas d'erreur, l'exception Java devient un **SOAP Fault** avec un code 500.

### Diapositive 9 : Portail patient, REST (50 s)
Le deuxième service est le Portail patient, en REST avec Spring MVC. Il respecte les cinq règles : des ressources avec des adresses claires, les verbes HTTP, le format JSON, un service sans état et des codes de statut. Il est documenté par un contrat OpenAPI et testé avec Swagger UI et SoapUI. Il propose aussi une vue FHIR, le standard de santé, en lecture.
Malek vous montre la séquence, puis le GraphQL et le gRPC.

---

## MALEK : diapositives 10 à 12 (2 min)

### Diapositive 10 : Séquence REST (35 s)
Voici la séquence pour créer un rendez-vous. La passerelle contrôle le jeton et le rôle. Le contrôleur valide les données. Le service réserve le créneau dans sa base. Au succès, on reçoit un **201**. Sinon : 400 pour une requête invalide, 403 pour un accès refusé, et 409 si le créneau est déjà pris.

### Diapositive 11 : Tableau de bord, GraphQL (40 s)
Le troisième service est le Tableau de bord, en **GraphQL**. Avec une seule requête, le client choisit exactement les champs voulus. Le service appelle le Portail patient pour le profil, et la Télémesure pour les mesures. Le schéma est décrit en SDL. La souscription `alertCreated` envoie les alertes en direct. Et si un service tombe, seul son champ échoue.

### Diapositive 12 : Télémesure, gRPC (45 s)
Le quatrième service est la Télémesure, en **gRPC**. gRPC propose quatre modes de communication, et nous en utilisons trois. En mode unaire, on consulte la dernière mesure. En streaming client, le simulateur envoie un flux de mesures. En streaming serveur, le service envoie chaque alerte dès sa création. Le format Protobuf est binaire, donc léger. Le service calcule le score NEWS2 de chaque mesure.
Nour poursuit avec l'orchestration.

---

## NOUR : diapositives 13 à 15 (2 min)

### Diapositive 13 : Orchestrateur (50 s)
Le cinquième service est l'Orchestrateur, qui assemble tout. Quand une alerte arrive, il joue quatre étapes. Un : la détection, en gRPC. Deux : la vérification de la couverture, en SOAP. Trois : l'envoi d'une ambulance, en REST. Quatre : la fiche du médecin, en GraphQL avec le résumé de l'IA.
Chaque étape a un **repli**. Si le SOAP est indisponible, on continue et on vérifie après coup. Si l'ambulance échoue après trois essais, on réserve un créneau d'urgence et on alerte l'administrateur.

### Diapositive 14 : Innovation IA (50 s)
Première innovation : l'IA, dans le Tri intelligent. D'abord un **score de risque de 0 à 100**, calculé par des règles explicables : NEWS2, âge, pathologie, oxygène. Le médecin voit les facteurs, donc la décision reste compréhensible. Ensuite un **résumé de trois à quatre phrases** écrit par un modèle de langage, avec la consigne de ne rien inventer. Le repli est obligatoire : sans clé d'API, sans réseau ou si le modèle est lent, un texte généré par modèle de phrases prend le relais.

### Diapositive 15 : Innovation visio (30 s)
Deuxième innovation : la téléconsultation. À la création d'un rendez-vous, le Portail génère un lien Jitsi Meet. Le nom de la salle est un hachage SHA-256 d'un secret et de l'identifiant, donc impossible à deviner. Le lien est renvoyé dans le champ `visioUrl`, et nous n'avons aucun serveur vidéo à maintenir.

---

## MALEK : diapositives 16 à 18 (1 min 30)

### Diapositive 16 : Microservices (30 s)
Merci Nour. Sur le plan des microservices : une base de données par service, un conteneur Docker par service, et une résilience avec reprises et disjoncteurs dans l'Orchestrateur.

### Diapositive 17 : Sécurité et surveillance (35 s)
Pour la sécurité, nous avons plusieurs couches : le jeton JWT et les rôles, WS-Security pour le SOAP, et le contrôle qui limite un patient à son propre dossier. Chaque requête porte un identifiant de suivi dans tous les journaux. Prometheus collecte les mesures de fonctionnement de sept services, et Grafana les affiche.

### Diapositive 18 : Principes de l'architecture orientée services (25 s)
Ces choix respectent les principes du cours : contrat standardisé, couplage lâche, autonomie, service sans état, composabilité et découvrabilité. Chaque service a son contrat : WSDL, OpenAPI, SDL ou fichier proto.

---

## NOUR : diapositives 19 à 21 (1 min 10)

### Diapositive 19 : Pourquoi chaque protocole (25 s)
Chaque technologie est placée où elle sert le mieux : SOAP pour le contrat strict et la sécurité, REST pour la simplicité, GraphQL pour regrouper les données, gRPC pour le flux continu, l'IA pour aider à décider vite, et la visio pour consulter à distance.

### Diapositive 20 : Démonstration (25 s)
Pour la démonstration, nous commençons par Swagger et SoapUI pour le REST et le SOAP, puis GraphiQL pour le tableau de bord. Ensuite nous lançons le simulateur de capteurs, nous suivons la chaîne d'urgence dans l'application avec le résumé de l'IA, et nous terminons avec Grafana.

### Diapositive 21 : Conclusion (20 s)
En conclusion : une architecture orientée services complète, des microservices autonomes, un processus d'urgence orchestré et résilient, et deux innovations, l'IA explicable et la visio sécurisée. Merci de votre attention, nous sommes prêts pour vos questions.

---

## Conseils

- Ne pas lire les diapositives : dire la phrase clé et laisser le schéma parler.
- Chaque passage de relais est une phrase de transition (« Malek va vous expliquer… », « Merci Nour »).
- Pendant la démonstration, garder le simulateur prêt : `docker compose --profile demo up sensor-simulator`.
- Questions probables : pourquoi contract-first, pourquoi une base par service, que se passe-t-il si un service tombe, l'IA remplace-t-elle le médecin (non, elle l'aide).
- Si le temps manque, raccourcir les diapositives 16 à 19.

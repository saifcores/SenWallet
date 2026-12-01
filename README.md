# SenWallet

> Simulateur de portefeuille numérique (digital wallet) pour la zone UEMOA, construit sur un ledger en partie double, en XOF.

SenWallet est une **étude de cas** : un projet d'apprentissage construit en public pour pratiquer, de bout en bout, la conception d'un wallet digital — ledger comptable, soldes, concurrence, rails de paiement, rapprochement et contraintes réglementaires BCEAO.

> **Avertissement** — SenWallet SA est un émetteur de monnaie électronique **fictif**. Ce projet n'est pas un produit financier, ne détient pas de fonds réels et n'est relié à aucun rail de paiement réel : PI-SPI, les opérateurs mobile money et les banques sont **simulés**.

---

## Sommaire

- [SenWallet](#senwallet)
  - [Sommaire](#sommaire)
  - [Pourquoi ce projet](#pourquoi-ce-projet)
  - [Fonctionnalités](#fonctionnalités)
  - [Concepts clés](#concepts-clés)
    - [Le ledger est la seule source de vérité](#le-ledger-est-la-seule-source-de-vérité)
    - [Trois soldes par wallet](#trois-soldes-par-wallet)
    - [Exemple d'écriture (P2P avec frais)](#exemple-décriture-p2p-avec-frais)
    - [Règles BCEAO appliquées (scénario fictif)](#règles-bceao-appliquées-scénario-fictif)
  - [Architecture](#architecture)
    - [Bounded contexts (DDD)](#bounded-contexts-ddd)
  - [Stack technique](#stack-technique)
  - [Structure du monorepo](#structure-du-monorepo)
  - [Démarrage rapide](#démarrage-rapide)
    - [Prérequis](#prérequis)
    - [Lancer l'environnement local](#lancer-lenvironnement-local)
    - [Services locaux](#services-locaux)
    - [Exemple : un transfert P2P](#exemple--un-transfert-p2p)
  - [Simulateurs et injection de pannes](#simulateurs-et-injection-de-pannes)
  - [Tests](#tests)
  - [Feuille de route](#feuille-de-route)
  - [Conventions de travail](#conventions-de-travail)
  - [Documentation](#documentation)
  - [Auteur et licence](#auteur-et-licence)

---

## Pourquoi ce projet

Un wallet ressemble à un solde et un bouton « Envoyer ». En dessous, tout repose sur la rigueur du ledger : que compte un top-up encore en attente ? Que faire d'un cash-out expiré chez l'opérateur mais peut-être versé ? Que se passe-t-il quand 100 transferts partent au même instant du même compte ?

SenWallet répond à ces questions par du code et par des tests qui les prouvent. L'architecture du ledger s'inspire de l'ebook de Modern Treasury [*Building a Digital Wallet: From Ledger to Launch*](https://www.moderntreasury.com/ebooks/building-a-digital-wallet-from-ledger-to-launch), adaptée au contexte UEMOA.

## Fonctionnalités

| Domaine       | MVP                                                                          |
| ------------- | ---------------------------------------------------------------------------- |
| Inscription   | Téléphone + OTP, KYC simulé par niveau (N1, N2, marchand)                    |
| Alimentation  | Virement PI-SPI entrant, top-up mobile money (Wave, Orange Money simulés)    |
| Transferts    | P2P par téléphone, alias ou QR, frais de 1 %                                 |
| Retraits      | Cash-out mobile money et PI-SPI sortant, avec suivi de l'ordre               |
| Paiements     | Paiement marchand par QR                                                     |
| Soldes        | Comptable, en attente, disponible ; solde à date                             |
| Conformité    | Plafonds BCEAO, règles LBC/FT simples, journal d'audit                       |
| Rapprochement | Banques, PI-SPI, opérateurs, couverture du cantonnement, détection de dérive |
| Back-office   | Recherche, gels, ajustements avec double validation (maker-checker)          |

## Concepts clés

### Le ledger est la seule source de vérité

- Chaque mouvement est une **transaction équilibrée** : Σ débits = Σ crédits, au moins deux écritures.
- Les écritures sont **immuables** ; une correction est une transaction inverse.
- Les montants sont des **entiers en XOF** (exposant 0) : `5 000 XOF` est stocké `5000`. Aucun flottant.
- Seul le service ledger écrit les soldes, dans la même transaction de base de données que les écritures.

### Trois soldes par wallet

| Solde                        | Inclut                                                | Usage                              |
| ---------------------------- | ----------------------------------------------------- | ---------------------------------- |
| **Comptable** (`posted`)     | Écritures réglées                                     | Rapprochement, relevés             |
| **En attente** (`pending`)   | Réglé + en cours                                      | Montrer l'argent en mouvement      |
| **Disponible** (`available`) | Réglé − sorties bloquées ; entrées en attente exclues | Ce que l'utilisateur peut dépenser |

Exemple : Adama a 49 500 XOF réglés et un top-up Wave de 20 000 en attente → comptable 49 500, en attente 69 500, **disponible 49 500**.

### Exemple d'écriture (P2P avec frais)

| Compte              |  Débit | Crédit |
| ------------------- | -----: | -----: |
| Wallet Adama        | 50 500 |        |
| Wallet Binta        |        | 50 000 |
| Revenus — frais P2P |        |    500 |

### Règles BCEAO appliquées (scénario fictif)

- Avoirs plafonnés à **4 000 000 XOF** par client et par émetteur ; rechargements plafonnés à **15 000 000 XOF** par mois (Instruction n° 020, en vigueur le 2 novembre 2026).
- Contrepartie de la monnaie électronique couverte à **100 %** par le cantonnement, dont **≥ 65 %** en dépôts à vue.
- Aucun crédit, aucun intérêt sur les fonds détenus.

Les plafonds sont de la **configuration datée**, jamais des constantes dans le code.

## Architecture

```mermaid
flowchart TB
    BO[Back-office]
    TEST[Clients de test]
    GW["Passerelle<br/>Traefik + Keycloak"]

    WALLET["Service wallet<br/>KYC, plafonds, frais, P2P"]
    PAYMENTS["Service paiements<br/>ordres, sagas, inbox"]
    LEDGER["Service ledger<br/>seul à écrire les soldes"]
    RECON["Rapprochement<br/>jobs, couverture"]
    SIM["Simulateurs<br/>PI-SPI, opérateurs, banques"]
    INFRA[("PostgreSQL · RabbitMQ outbox · MinIO")]

    BO --> GW
    TEST --> GW
    GW --> WALLET
    GW --> PAYMENTS
    WALLET --> PAYMENTS
    PAYMENTS --> SIM
    WALLET --> LEDGER
    PAYMENTS --> LEDGER
    RECON --> LEDGER
    SIM --> RECON
    LEDGER --> INFRA
```

Principes :

1. **Ledger isolé** : service et base dédiés.
2. **Idempotence de bout en bout** : `Idempotency-Key` à l'API, `external_id` déterministe au ledger, inbox dédoublonnée pour les callbacks.
3. **Outbox transactionnelle** : livraison « au moins une fois », consommateurs idempotents.
4. **Sagas orchestrées** : chaque mouvement externe est une machine à états explicite. Un délai dépassé mène à l'état « inconnu », jamais à un échec automatique.
5. **Pannes comme fonctionnalité** : les simulateurs exposent une API d'injection de pannes.

### Bounded contexts (DDD)

| Contexte         | Sous-domaine | Agrégats principaux                                            |
| ---------------- | ------------ | -------------------------------------------------------------- |
| `ledger`         | Cœur         | `LedgerAccount`, `LedgerTransaction`, `AccountCategory`        |
| `wallet`         | Cœur         | `Customer`, `Wallet`, `Transfer`, `FeeSchedule`, `LimitPolicy` |
| `payments`       | Support      | `PaymentOrder`, `CallbackInboxEntry`                           |
| `reconciliation` | Support      | `ReconciliationRun`, `Match`, `Break`, `CoverageReport`        |

Chaque contexte est découpé en quatre modules Gradle — `domain` (Java pur), `application`, `infrastructure`, `boot` — et les règles de dépendance sont vérifiées par ArchUnit.

## Stack technique

| Besoin               | Choix                                                       |
| -------------------- | ----------------------------------------------------------- |
| Langage              | Java 25 (LTS), threads virtuels                             |
| Framework            | Spring Boot 4.x, Spring Web MVC                             |
| Build                | Gradle (Kotlin DSL), version catalog, plugins de convention |
| Base de données      | PostgreSQL 16, une base par service, migrations Flyway      |
| Persistance ledger   | `JdbcClient` (SQL explicite, sans JPA)                      |
| Messagerie           | RabbitMQ (Spring AMQP)                                      |
| Sécurité             | Keycloak, Spring Security OAuth2 Resource Server            |
| Passerelle           | Traefik                                                     |
| Résilience           | Resilience4j                                                |
| Stockage de fichiers | MinIO                                                       |
| Observabilité        | Micrometer, OpenTelemetry, Prometheus, Grafana, Loki, Tempo |
| Tests                | JUnit 5, jqwik, Testcontainers, ArchUnit, WireMock, k6      |

## Structure du monorepo

```text
senwallet/
├── settings.gradle.kts
├── gradle/libs.versions.toml      # versions centralisées
├── build-logic/                   # plugins de convention
├── platform/
│   ├── shared-kernel/             # Money XOF, identifiants, DomainEvent
│   ├── event-contracts/           # événements publiés (records + JSON Schema)
│   ├── event-inbox/               # consommation idempotente (processed_events)
│   └── test-support/              # Testcontainers, fixtures
├── contexts/
│   ├── ledger/          {domain, application, infrastructure, boot}
│   ├── wallet/          {domain, application, infrastructure, boot}
│   ├── payments/        {domain, application, infrastructure, boot}
│   └── reconciliation/  {domain, application, infrastructure, boot}
├── simulators/          {pispi, mno, bank}
├── backoffice/
├── contracts/openapi/             # contrats HTTP entre contextes
├── tests/               {property, integration, load}
├── docs/milestones/               # notes de fin de jalon
└── deploy/docker-compose.yml
```

## Démarrage rapide

> Les commandes ci-dessous deviennent disponibles au fil des jalons : le socle (M0) permet le build et la base, les services s'ajoutent ensuite.

### Prérequis

- JDK 25
- Docker et Docker Compose
- Git

### Lancer l'environnement local

```bash
git clone https://github.com/saifcores/SenWallet.git
cd SenWallet

# Compiler et lancer tous les tests (JAVA_HOME sur un JDK 25)
./gradlew build

# Démarrer l'infrastructure et les services (les jars d'abord)
./gradlew :contexts:ledger:ledger-boot:bootJar :contexts:wallet:wallet-boot:bootJar \
  :contexts:payments:payments-boot:bootJar \
  :contexts:reconciliation:reconciliation-boot:bootJar \
  :simulators:pispi:bootJar :simulators:mno:bootJar :simulators:bank:bootJar
cp deploy/.env.example deploy/.env
docker compose -f deploy/docker-compose.yml up -d --build --wait
curl http://localhost:8002/actuator/health
curl http://localhost:8001/actuator/health
curl http://localhost:8003/actuator/health
curl http://localhost:8004/actuator/health
curl -k https://localhost/api/actuator/health
curl http://localhost:9101/actuator/health
```

> Depuis M2, le script d'initialisation crée deux rôles (`ledger_owner`, `ledger_app`, ADR-20). Un volume créé avant M2 doit être recréé une fois : `docker compose -f deploy/docker-compose.yml down -v`.
>
> Depuis M3, Compose démarre aussi RabbitMQ (exchange topic `ledger`, utilisateur `senwallet`).
>
> Depuis M4, le même volume crée `wallet_owner` et `wallet_app` (ADR-22) et Compose démarre le wallet sur le port 8001. Un volume créé avant M4 doit être recréé une fois.
>
> Depuis M5, Compose démarre Keycloak (realm `senwallet`, issuer public `http://localhost:8080/realms/senwallet`) et Traefik (TLS auto-signé sur 443). `curl -k` ignore le certificat. Les API wallet et ledger exigent un jeton, sauf `POST /customers` et `/actuator/health`.
>
> Depuis M6, Compose démarre un magasin d'objets S3-compatible (port 9000) et cinq simulateurs (9101–9105).
>
> Depuis M7, le même volume crée `payments_owner` et `payments_app` (ADR-25) et Compose démarre les paiements sur le port 8003. Un volume créé avant M7 doit être recréé une fois. Les callbacks des simulateurs partent vers `http://payments:8003` (`CALLBACK_BASE_URL`). La passerelle route `/api/topups`, `/api/withdrawals`, `/api/pispi-transfers` et `/api/payment-orders` vers ce service ; les webhooks restent hors passerelle.
>
> Depuis M8, le même volume crée `recon_owner` et `recon_app` (ADR-26) et Compose démarre le rapprochement sur le port 8004, hors passerelle. Un volume créé avant M8 doit être recréé une fois. Le service lit les relevés dans le magasin S3 et les rapports des simulateurs, et appelle le ledger avec le client `recon-service`.

Le contrat de l'API du ledger est dans [`contracts/openapi/ledger.yaml`](contracts/openapi/ledger.yaml).

### Services locaux

| Conteneur                                                 | Rôle                                                                   | Port      |
| --------------------------------------------------------- | ---------------------------------------------------------------------- | --------- |
| `gateway`                                                 | Traefik : TLS, routage, quotas                                         | 443       |
| `keycloak`                                                | Authentification OIDC                                                  | 8080      |
| `wallet`                                                  | Service wallet (jeton `customer` requis)                               | 8001      |
| `ledger`                                                  | Service ledger (jeton de service requis, non exposé par la passerelle) | 8002      |
| `payments`                                                | Service paiements                                                      | 8003      |
| `recon`                                                   | Rapprochement (jeton de service, hors passerelle)                      | 8004      |
| `backoffice`                                              | Interface web interne                                                  | 3000      |
| `postgres`                                                | PostgreSQL 16                                                          | 5432      |
| `rabbitmq`                                                | Broker de messages                                                     | 5672      |
| `minio`                                                   | Magasin d'objets S3 (relevés ; S3Mock en local)                        | 9000      |
| `sim-pispi`, `mno-wave`, `mno-orange`, `bank-a`, `bank-b` | Simulateurs                                                            | 9101–9105 |

### Exemple : un transfert P2P

```bash
TOKEN=$(curl -s http://localhost:8080/realms/senwallet/protocol/openid-connect/token \
  -d grant_type=password \
  -d client_id=wallet-web \
  -d username=adama \
  -d password=password \
  | python3 -c "import json,sys; print(json.load(sys.stdin)['access_token'])")

curl -k -X POST https://localhost/api/transfers \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: 3f1c9a52-7d0e-4b8a-9f21-6c2d5e8a1b44" \
  -H "Content-Type: application/json" \
  -d '{
        "from_wallet_id": "<wallet_adama>",
        "to_phone": "+221770000000",
        "amount": 50000,
        "currency": "XOF"
      }'
```

L'utilisateur `adama` / `password` a le rôle `customer`. Un appel direct au ledger sans jeton de service (`wallet-service`) répond 401.

Rejouer la même requête avec la même `Idempotency-Key` renvoie la même réponse sans créer de second transfert.

## Simulateurs et injection de pannes

Chaque simulateur expose une API métier (vue par la plateforme) et une API de contrôle (vue par les tests).

```bash
# Le prochain cash-out Orange Money expire, puis réussit 2 minutes plus tard
curl -X POST http://localhost:9103/control/faults \
  -H "Content-Type: application/json" \
  -d '{
        "operation": "disbursements",
        "mode": "timeout_then_success",
        "probability": 1.0,
        "delay_ms": 120000,
        "count": 1
      }'
```

Modes disponibles : `reject`, `latency`, `timeout_then_success`, `timeout_then_failure`, `duplicate_callback`, `out_of_order_callback`, `float_exhausted`, `missing_statement_line`, `wrong_amount`.

## Tests

```bash
./gradlew test               # unitaires + propriétés (jqwik) + ArchUnit
./gradlew integrationTest    # Testcontainers (Docker requis) ; inclus dans ./gradlew build
k6 run tests/load/p2p.js     # charge (à partir du jalon M10)
```

Tests emblématiques :

| Test                                               | Ce qu'il prouve                          |
| -------------------------------------------------- | ---------------------------------------- |
| Propriété sur 10 000 transactions aléatoires       | Σ débits = Σ crédits, toujours           |
| 1 000 rejeux du même transfert                     | Une seule transaction créée              |
| 100 débits concurrents de 20 000 sur 1 000 000 XOF | Exactement 50 succès, aucun découvert    |
| Crédit au-delà du plafond de 4 000 000 XOF         | Rejet 422, rien d'écrit                  |
| Cash-out expiré puis réussi                        | Posté une seule fois                     |
| Ligne manquante dans un relevé bancaire            | Écart détecté, ligne en compte d'attente |

## Feuille de route

Le projet avance par jalons ; un jalon n'est terminé que lorsque ses tests passent en CI.

| Jalon | Contenu                                                  | État    |
| ----- | -------------------------------------------------------- | ------- |
| M0    | Socle du monorepo : Gradle, CI, Docker Compose, ArchUnit | Terminé |
| M1    | Domaine du ledger en Java pur, tests de propriété        | Terminé |
| M2    | Persistance PostgreSQL, algorithme de posting, API REST  | Terminé |
| M3    | Outbox, RabbitMQ, contrats d'événements                  | Terminé |
| M4    | Contexte wallet : KYC, plafonds, frais, P2P              | Terminé |
| M5    | Passerelle Traefik, Keycloak, jetons de service          | Terminé |
| M6    | Simulateurs PI-SPI, opérateurs, banques, pannes          | Terminé |
| M7    | Contexte paiements : sagas, inbox, enquêtes de statut    | Terminé |
| M8    | Rapprochement, couverture, dérive                        | Terminé |
| M9    | Back-office, double validation, AML                      | À faire |
| M10   | Observabilité, charge, reprise après sinistre            | À faire |

## Conventions de travail

- **Branches** : une branche par jalon, ex. `milestone/m2-ledger-persistence`, fusionnée par pull request.
- **Tags** : un tag Git par jalon terminé (`m0` … `m10`).
- **CI** : build → tests unitaires et propriétés → ArchUnit → tests d'intégration → (à partir de M10) charge courte.
- **Migrations** : Flyway, versionnées, jamais modifiées après fusion.
- **Décisions** : chaque choix structurant est consigné dans un ADR.
- **Fin de jalon** : une note dans `docs/milestones/Mx.md` — ce qui a été construit, appris, et ce qui reste.

## Documentation

- Dossier d'architecture
- Plan de réalisation par jalons
- Source d'inspiration : [Modern Treasury — Building a Digital Wallet: From Ledger to Launch](https://www.moderntreasury.com/ebooks/building-a-digital-wallet-from-ledger-to-launch)
- Réglementation : [BCEAO — Instruction n° 020 modifiant l'Instruction n° 008-05-2015](https://www.bceao.int/fr/reglementations/instruction-ndeg-020-portant-modification-de-linstruction-ndeg-008-05-2015-du-21) · [PI-SPI](https://www.bceao.int/fr/content/lancement-officiel-de-la-plateforme-interoperable-du-systeme-de-paiement-instantane-pi-spi)

## Auteur et licence

Projet conçu et développé par **Saifcore - Saïfoulaye Diallo** (Dakar, Sénégal).

Licence : [MIT](LICENSE).

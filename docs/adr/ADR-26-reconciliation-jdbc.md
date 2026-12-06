# ADR-26 — Rapprochement en SQL explicite, correspondance en quatre temps

- Statut : accepté
- Date : 18 novembre 2026
- Jalon : M8

## Contexte

Le dossier décrit un service de rapprochement qui compare les relevés et
fichiers de règlement au ledger, sans jamais écrire un solde de wallet. ADR-13
et ADR-25 fixent le SQL explicite pour le ledger et les paiements.

## Décision

- Quatre modules `contexts/reconciliation`. Flyway tourne en `recon_owner`,
  le service en `recon_app`. Les dépôts sont des classes `JdbcClient`.
- Un run est une source et une date métier (`Africa/Dakar`). Relancer le même
  couple remplace le run précédent.
- L'ordre de correspondance est : identifiant du rail, puis le même identifiant
  derrière un préfixe (`topup:`, `cashout:`, `pispi-in:`, `pispi-out:`), puis
  montant + téléphone (s'il est présent des deux côtés) + fenêtre de 10 minutes.
  Seuls les deux premiers soldent une ligne. Le troisième est un écart
  `review`. Tout le reste est un écart `suspense`.
- Les lignes de règlement dont le statut n'est pas `posted`, `succeeded` ou
  `completed` sont ignorées : un ordre encore en cours n'est pas un écart.
- `POST /reconciliation-runs` déclenche un job sans attendre le cron, pour les
  tests. Le service n'est pas exposé par la passerelle.

## Alternatives écartées

- Lire la base du ledger : les contextes n'échangent que par HTTP et par
  événements.
- Poster la ligne manquante sur le compte d'attente : le rapprochement n'écrit
  pas de solde. L'écart est conservé pour M9.

## Conséquences

- `deploy/postgres/init/04-recon.sh` crée la base et les deux rôles. Un volume
  Docker créé avant M8 doit être recréé une fois.
- Le client Keycloak `recon-service` porte les audiences `ledger` et `recon`.

# ADR-27 — Catégories de couverture et gel des émissions

- Statut : accepté
- Date : 18 novembre 2026
- Jalon : M8

## Contexte

La monnaie électronique doit être couverte à 100 %, dont au moins 65 % en
dépôts à vue. Le dossier demande aussi un scan de dérive dans le service
ledger, parce qu'il est le seul à lire `ledger_entries` et `account_balances`.

## Décision

- Trois catégories, par ledger : `E_MONEY`, `COVERAGE_SIGHT`,
  `COVERAGE_OTHER`. Le solde posté d'une catégorie somme les compteurs selon
  la normalité de chaque compte.
- Les wallets clients rejoignent `E_MONEY` à `wallet.created`. Les comptes de
  cantonnement (banque A, banque B, autres) sont ouverts avec les comptes de
  rails et tagués `recon_source`.
- Couverture = vue + autres. Écart si l'encours est positif et la couverture
  lui est inférieure, ou si la couverture est positive et la part à vue est
  strictement sous 65 %. 65 % juste est accepté.
- `coverage.breach` gèle les recharges, les cash-out et le PI-SPI entrant ou
  sortant (422 `coverage_breach`). Le P2P n'est pas gelé. `coverage.restored`
  lève le gel.
- `DriftScanner`, dans le ledger, réécrit les quatre compteurs qui divergent
  et publie `ledger.balance.drift_detected`. Il ne crée pas d'écriture.

## Alternatives écartées

- Une constante 65 dans le code des paiements : le seuil est calculé dans le
  domaine de rapprochement, à partir des totaux lus au ledger.
- Reconstruire les compteurs en insérant une écriture d'ajustement : une
  dérive est un bug de compteur, pas un mouvement métier.

## Conséquences

- La migration ledger `V3__account_categories.sql` n'est pas rejouée.
- L'agrégateur des comptes asynchrones reste au jalon M10.

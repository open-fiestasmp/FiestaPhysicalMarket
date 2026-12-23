# Changelog

## 0.3.2

- Skip ledger writes when the next bank fee is not due.

## 0.3.1

- Center the shop controls and show the emerald bank balance at the top.
- Route `/shop` to the emerald catalog when a legacy DeluxeMenus shop is present.

## 0.3.0

- Added a free Claim Shovel to `/shop`; right-click runs the player's normal
  `/claim` command.
- Allowed zero-price catalog items without debiting the bank.

## 0.2.0

- Added a persistent digital emerald bank with journaled physical deposits and
  withdrawals.
- Added a configurable monthly bank fee measured in Overworld Minecraft days,
  including offline balances and fractional fee carry.
- Added the 34-item emerald purchase catalog and bank-paid confirmation flow.
- Added bank and shop GUI entry points while preserving the player market and
  physical barrel workflows.
- Added ledger tests for fee timing, fractional rounding, persistence, purchase
  surcharges, and replay safety.

## 0.1.0

- Added physical-emerald listings, auction barrels, claims, and transaction
  recovery journaling.

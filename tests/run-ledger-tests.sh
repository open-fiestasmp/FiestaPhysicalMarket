#!/usr/bin/env bash
set -euo pipefail

if [[ ! -f "${GSON_JAR:-}" ]]; then
  echo 'Set GSON_JAR to the Gson jar.' >&2
  exit 2
fi

root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
sources="$root/core/com/fiesta/auction"

javac -proc:none -cp "$GSON_JAR" -d "$work" \
  "$sources"/{AuctionLedger,EmeraldPlanner,InventoryJournal,LegacyExpansionCheck,MarketDispatcher,TransactionCoordinator}.java \
  "$root"/core/*Test.java

for test in EmeraldPlannerTest LedgerTest BankLedgerTest JournalTest CoordinatorTest MarketRecoveryTest DispatcherTest CrashRecoveryTest LegacyExpansionCheckTest; do
  java -cp "$work:$GSON_JAR" "$test"
done

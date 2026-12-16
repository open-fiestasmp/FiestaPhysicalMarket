# FiestaPhysicalMarket

FiestaPhysicalMarket is a Paper-family Minecraft plugin for a physical emerald
economy, a digital emerald bank, player listings, auctions, and claimable
market payouts. It was developed for FiestaSMP and targets Purpur/Paper
1.21.11. Some inventory verification code uses version-specific server internals;
rebuild and test against the exact server version before using another version.

## Features

- `/bank` opens the emerald bank. `/bank balance`, `/bank deposit
  <amount|all>`, and `/bank withdraw <amount|all>` are also available.
- Deposits and withdrawals move physical emeralds into or out of journaled
  digital balances. Balances are stored in thousandths of an emerald so fees
  and fractional payouts are represented without floating-point rounding.
- A configurable 1–5% bank fee is charged every 30 Overworld Minecraft days
  (720,000 full world ticks by default). The default fee is 1%; offline player
  balances are included. Configure the fee recipient for your own server.
- `/shop` opens a centered, paginated buy-only catalog paid from the digital bank. The
  balance button at the top opens the bank. Page controls sit along the bottom.
  The plugin handles `/shop` before legacy DeluxeMenus shop menus. The
  configured shop surcharge is shown before purchase confirmation. The free
  Claim Shovel right-clicks the normal `/claim` command and keeps the claim
  plugin's permission and chunk-limit checks.
- `/market` and `/shop market` open player listings. `/ah` opens auctions.
  Players can also create physical market/auction barrels and collect payouts
  with `/claims`.
- Journaled inventory and ledger transactions support recovery after an
  interrupted operation. Conflicting recovery records are retained for staff
  investigation rather than silently discarded.

This plugin does not convert Vault balances or other dollar currencies into
emeralds.

## Requirements

- Java 21 or later for the server version in use.
- Purpur/Paper 1.21.11 and a matching server jar/libraries directory for
  compilation.
- PlaceholderAPI and AuthMe plugins at runtime.

The public repository contains source and sample configuration only. It does
not contain a production server configuration, credentials, player data,
world files, backups, or compiled server-specific binaries.

## Build

Set `FIESTA_SERVER_HOME` to a local Paper/Purpur server installation with its
matching server jar, `libraries/`, and `plugins/PlaceholderAPI.jar`. The build
script only reads those dependency files; it does not copy or modify the server.

```sh
export FIESTA_SERVER_HOME=/path/to/your/paper-server
./build.sh
```

The output is `dist/FiestaPhysicalMarket.jar`. Keep `market-enabled: false`
until the server-specific fee recipients and release checks are configured.
Do not publish a live config file: set `online-fee-owner` and `shop-fee-owner`
to the intended account UUIDs on the target server.

## Tests

The core test runner uses the same local server dependency classpath and
creates disposable temporary files only:

```sh
export FIESTA_SERVER_HOME=/path/to/your/paper-server
./tests/run-core-tests.sh
```

The deployed build was also checked with isolated server fixtures and a
representative plugin-stack fixture. Those private fixture scripts, server
jars, logs, and production plugin configs are intentionally not included here.

## Commands

| Command | Purpose |
| --- | --- |
| `/bank` | Open the digital emerald bank |
| `/bank balance` | Show the digital balance |
| `/bank deposit <amount\|all>` | Deposit physical emeralds or blocks |
| `/bank withdraw <amount\|all>` | Withdraw physical emeralds |
| `/shop` | Open the fixed buy-only shop |
| `/shop market` or `/market` | Browse player listings |
| `/ah` | Open auctions |
| `/claims` | Collect pending market payouts |
| `/fiestamarket status` | Inspect recovery status (operator permission) |

## Configuration

`src/config.yml` is a disabled sample. Before enabling the market, configure
the online-market and shop fee recipients and review fee percentages. The bank
fee period counts Overworld game ticks, not real-world time. The first monthly
fee is scheduled one configured period after bank initialization.

See [CHANGELOG.md](CHANGELOG.md) for the current project release notes.

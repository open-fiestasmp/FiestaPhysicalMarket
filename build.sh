#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${FIESTA_SERVER_HOME:-}" ]]; then
  echo 'Set FIESTA_SERVER_HOME to a local Paper/Purpur server installation.' >&2
  exit 2
fi

server_home=$(cd "$FIESTA_SERVER_HOME" && pwd)
server_jar=${FIESTA_SERVER_JAR:-"$server_home/versions/1.21.11/purpur-1.21.11.jar"}
placeholder_api=${PLACEHOLDER_API_JAR:-"$server_home/plugins/PlaceholderAPI.jar"}
if [[ ! -f "$server_jar" || ! -f "$placeholder_api" || ! -d "$server_home/libraries" ]]; then
  echo 'Expected the matching server jar, libraries/, and PlaceholderAPI.jar under FIESTA_SERVER_HOME.' >&2
  echo 'Override FIESTA_SERVER_JAR or PLACEHOLDER_API_JAR if your layout differs.' >&2
  exit 2
fi

libraries=$(find "$server_home/libraries" -type f -name '*.jar' -print | paste -sd:)
classpath="$server_jar:$placeholder_api:$libraries"
root=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$root/dist"

javac -proc:none -cp "$classpath" -d "$work" \
  "$root"/core/com/fiesta/auction/*.java \
  "$root"/src/com/fiesta/auction/*.java
cp "$root/src/plugin.yml" "$root/src/config.yml" "$root/src/shop.yml" "$work/"
jar cf "$root/dist/FiestaPhysicalMarket.jar" -C "$work" .
sha256sum "$root/dist/FiestaPhysicalMarket.jar"

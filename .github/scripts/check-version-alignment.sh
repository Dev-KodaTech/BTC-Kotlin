#!/usr/bin/env bash
# Falha quando `kotlin` ou `kotlinx-serialization` diferem entre os catálogos dos três builds
# (research.md R-10). O Gradle não detecta essa divergência sozinho.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
catalogs=(shared backend frontend)
keys=(kotlin kotlinx-serialization)

# Lê `<chave> = "<versão>"` dentro da seção [versions] de um catálogo.
read_version() {
    local file="$1" key="$2"
    awk -v key="$key" '
        /^\[/ { in_versions = ($0 ~ /^\[versions\][[:space:]]*$/); next }
        in_versions {
            line = $0
            sub(/#.*/, "", line)
            if (match(line, "^[[:space:]]*" key "[[:space:]]*=")) {
                value = substr(line, RLENGTH + 1)
                gsub(/[[:space:]"]/, "", value)
                print value
                exit
            }
        }
    ' "$file"
}

status=0
for key in "${keys[@]}"; do
    reference=""
    for build in "${catalogs[@]}"; do
        file="$root/$build/gradle/libs.versions.toml"
        if [[ ! -f "$file" ]]; then
            echo "ERRO: catálogo ausente: $build/gradle/libs.versions.toml" >&2
            status=1
            continue
        fi
        version="$(read_version "$file" "$key")"
        if [[ -z "$version" ]]; then
            echo "ERRO: chave '$key' ausente em [versions] de $build/gradle/libs.versions.toml" >&2
            status=1
            continue
        fi
        printf '%-22s %-9s %s\n' "$key" "$build" "$version"
        if [[ -z "$reference" ]]; then
            reference="$version"
        elif [[ "$version" != "$reference" ]]; then
            echo "ERRO: '$key' diverge: $build usa $version, esperado $reference" >&2
            status=1
        fi
    done
done

if [[ $status -eq 0 ]]; then
    echo "OK: versões alinhadas nos três builds."
fi
exit $status

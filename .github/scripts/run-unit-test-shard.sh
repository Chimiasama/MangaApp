#!/usr/bin/env bash
set -euo pipefail

shard="${1:?Informe o número do grupo}"
shard_count="${2:?Informe o total de grupos}"
if ! [[ "$shard" =~ ^[1-9][0-9]*$ && "$shard_count" =~ ^[1-9][0-9]*$ ]] || (( shard > shard_count )); then
  echo "Grupo inválido: $shard/$shard_count" >&2
  exit 2
fi

mapfile -t test_files < <(find app/src/test/java -type f -name '*Test.kt' | sort)
if (( ${#test_files[@]} == 0 )); then
  echo "Nenhum arquivo de teste *Test.kt foi encontrado em app/src/test/java." >&2
  exit 2
fi

filters=()
for index in "${!test_files[@]}"; do
  if (( index % shard_count + 1 == shard )); then
    file="${test_files[$index]}"
    package_name="$(sed -nE 's/^package[[:space:]]+([^[:space:]]+).*/\1/p' "$file" | head -n 1)"
    class_name="$(basename "$file" .kt)"
    if [[ -z "$package_name" ]] || ! grep -qE "^[[:space:]]*(abstract[[:space:]]+|open[[:space:]]+|internal[[:space:]]+|private[[:space:]]+)*class[[:space:]]+$class_name([[:space:]]|\\()" "$file"; then
      echo "Não foi possível identificar a classe de teste em $file." >&2
      exit 2
    fi
    filters+=(--tests "$package_name.$class_name")
  fi
done

echo "Executando $((${#filters[@]} / 2)) classes de teste no grupo $shard/$shard_count."
./gradlew :app:testDebugUnitTest "${filters[@]}" --stacktrace --no-daemon --console=plain

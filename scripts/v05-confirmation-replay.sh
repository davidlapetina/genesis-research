#!/usr/bin/env bash
set -euo pipefail

run=${1:?Pass the confirmation directory}
core=${2:?Pass the frozen original discovery JAR}
learner=${3:?Pass the learning JAR}
linear=${4:?Pass the linear checkpoint}
neural=${5:?Pass the reference checkpoint}
out=$(mktemp -d "$run/end-to-end-XXXXXXXX")
counter=0
while IFS= read -r branch; do
  counter=$((counter+1))
  request="$(dirname "$branch")/frontier.json"
  lab="$(dirname "$(dirname "$branch")")"
  universe="${lab%-lab}"
  for policy in v02-size interest java-linear java-reference; do
    dest="$out/$counter-$policy"
    mkdir "$dest"
    /usr/bin/time -p bash -c '
      set -euo pipefail
      case "$1" in
        java-linear) java -Xmx512m -jar "$2" choose "$3" "$5" "$6/choice.json" ;;
        java-reference) java -Xmx512m -jar "$2" choose "$4" "$5" "$6/choice.json" ;;
        v02-size) jq -e "{version:1,request:.id,action:([.actions[] | select(.valid)]|min_by(.legacyRank)|.id)}" "$5" > "$6/choice.json" ;;
        interest) jq -e "{version:1,request:.id,action:([.actions[] | select(.valid)]|sort_by(-.heuristic,.legacyRank)|first|.id)}" "$5" > "$6/choice.json" ;;
      esac
      java -Xmx256m -jar "$7" policy-apply "$8" "$6/branch" "$5" "$6/choice.json"
    ' _ "$policy" "$learner" "$linear" "$neural" "$request" "$dest" "$core" "$universe" > "$dest/apply.json" 2> "$dest/time.log"
    jq -e --arg selected "$(jq -er .action "$dest/choice.json")" --arg request "$(jq -er .id "$request")" --arg p "$policy"       --argjson actions "$(jq -c .actions "$request")" '
      any(.decisions[] | select(.request==$request) | .choices[]; .policy==$p and $actions[.action].id==$selected)
    ' "$run/results.json" > /dev/null
  done
done < <(jq -r '.branches|keys[]' "$run/lock.json")
printf '%s\n' "$out"

#!/usr/bin/env bash
# Sends the APK given as the argument to RuStore for review; it's published once approved.
# The rest of the page comes from the version that is live there.
# https://www.rustore.ru/help/work-with-rustore-api/api-upload-publication-app/
set -euo pipefail

apk=$1
: "${RUSTORE_PRIVATE_KEY:?is not set in the release environment}"
site=${RUSTORE_API:-https://public-api-m.rustore.ru}/public
app=$site/v1/application/io.github.monosans.grafema/version
code=$(grep -oP 'versionCode = \K\d+' app/build.gradle.kts)

# Prints the body of the answer. An error can come with the status 200 too.
# The certificate of the API leads to a Russian root that is trusted for these requests only.
call() {
  local answer
  if ! answer=$(curl --silent --show-error --fail-with-body --max-time 300 \
    --cacert .github/rustore-ca.pem "$@") ||
    ! jq --exit-status '.code == "OK"' <<< "$answer" > /dev/null; then
    echo "$answer" >&2
    return 1
  fi
  jq .body <<< "$answer"
}

send() {
  call --header "Public-Token: $token" "$@"
}

# What the settings of the app say about this version, in Russian.
news() {
  local name
  tr --delete '\n ' < app/src/main/kotlin/io/github/monosans/grafema/ui/News.kt |
    grep -oP "Release\($code,.*?\)\)" | grep -oP 'R\.string\.\K\w+' |
    while read -r name; do
      grep -oP "name=\"$name\">\K.*(?=</string>)" app/src/main/res/values-ru/strings.xml |
        sed 's/\\\(["'\'']\)/\1/g; s/&lt;/</g; s/&amp;/\&/g; s/^/• /'
    done
}

key=$(mktemp)
trap 'rm "$key"' EXIT
base64 --decode <<< "$RUSTORE_PRIVATE_KEY" > "$key"
now=$(date +%Y-%m-%dT%H:%M:%S.%3N%:z)
signature=$(printf %s "$RUSTORE_KEY_ID$now" |
  openssl dgst -sha512 -sign "$key" -keyform DER | base64 --wrap 0)
token=$(jq --null-input --arg id "$RUSTORE_KEY_ID" --arg now "$now" --arg signature "$signature" \
  '{keyId: $id, timestamp: $now, signature: $signature}' |
  call --json @- "$site/auth/" | jq --raw-output .jwe)

# A rerun finds the version already sent.
versions=$(send "$app?size=100")
status=$(jq --raw-output --argjson code "$code" '
  [.content[] | select(.versionCode == $code) | .versionStatus
    | select(IN("DRAFT", "DELETED_DRAFT", "ARCHIVED", "AUTO_CHECK_FAILED",
      "REJECTED_BY_MODERATOR", "REJECTED_BY_SECURITY") | not)][0] // empty' <<< "$versions")
if [[ -n $status ]]; then
  echo "Version $code is already there: $status"
  exit
fi

changes=$(news || true)
changes=${changes:-Исправления и мелкие улучшения.}

# An app can have one draft. The one with the same news and no newer version is left by a run that
# failed halfway; any other may be made by hand and stays.
drafts=$(jq --raw-output --arg changes "$changes" --argjson code "$code" '
  def words: [splits("\\s+") | select(. != "")];
  .content[] | select(.versionStatus == "DRAFT")
    | ((.whatsNew // "" | words) == ($changes | words) and (.versionCode // 0) <= $code) as $ours
    | "\(.versionId) \($ours)"' <<< "$versions")
while read -r id ours; do
  if [[ $ours == false ]]; then
    echo "The draft $id isn't from this release: send it or delete it in the console, then rerun" >&2
    exit 1
  elif [[ $ours == true ]]; then
    send --request DELETE "$app/$id" > /dev/null
    echo "Deleted the draft $id"
  fi
done <<< "$drafts"

draft=$(jq --null-input --arg changes "$changes" \
  '{whatsNew: $changes, publishType: "INSTANTLY"}' | send --json @- "$app")
send --form "file=@$apk" "$app/$draft/apk?isMainApk=true&servicesType=Unknown" | jq .
send --request POST "$app/$draft/commit"

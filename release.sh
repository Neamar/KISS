#!/usr/bin/env bash
# Cut a release: bump version, build signed AAB + APK, tag, push (F-Droid picks up the tag),
# optionally promote the current open-testing release to production, upload the new AAB to open testing,
# and create the GitHub release with the APK attached.
#
# Usage: ./release.sh patch|minor [notes-file]
#   notes-file: longer changelog for GitHub and Telegram (Play/F-Droid keep the 500 characters fastlane one)
#
# Required env:
#   KEYSTORE_FILE, KEY_ALIAS      release keystore (passwords are prompted if KEYSTORE_PASSWORD/KEY_PASSWORD are unset)
#   PLAY_CREDENTIALS              path to the Google Play service account JSON
# Optional env:
#   TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID   announce the release on Telegram
set -euo pipefail
cd "$(dirname "$0")"

bump=${1:-}
[[ $bump == patch || $bump == minor ]] || { echo "Usage: $0 patch|minor [notes-file]" >&2; exit 1; }
long_notes=${2:-}
[[ -z $long_notes || -s $long_notes ]] || { echo "Missing $long_notes" >&2; exit 1; }
: "${KEYSTORE_FILE:?}" "${KEY_ALIAS:?}" "${PLAY_CREDENTIALS:?}"

branch=$(git branch --show-current)
[[ -n $branch ]] || { echo "Not on a branch" >&2; exit 1; }
# Hotfix releases are cut from a branch off the previous tag, everything else from master
[[ $branch == master ]] || echo "WARNING: releasing from $branch, not master" >&2
[[ -z $(git status --porcelain) ]] || { echo "Working tree not clean" >&2; exit 1; }
git fetch -q origin "$branch"
[[ $(git rev-parse HEAD) == $(git rev-parse "origin/$branch") ]] || { echo "$branch is not in sync with origin/$branch" >&2; exit 1; }

old_code=$(sed -n 's/^ *versionCode \([0-9]*\)$/\1/p' app/build.gradle)
old_name=$(sed -n 's/^ *versionName "\(.*\)"$/\1/p' app/build.gradle)
IFS=. read -r major minor patch <<< "$old_name"
if [[ $bump == minor ]]; then minor=$((minor + 1)); patch=0; else patch=$((patch + 1)); fi
code=$((old_code + 1))
name="$major.$minor.$patch"

notes="fastlane/metadata/android/en-US/changelogs/$code.txt"
copied=()
if [[ $bump == patch && ! -e $notes ]]; then
    # Patch releases reuse the previous changelog, in every language
    for f in fastlane/metadata/android/*/changelogs/"$old_code".txt; do
        cp "$f" "${f%/*}/$code.txt"
        copied+=("${f%/*}/$code.txt")
    done
fi
[[ -s $notes ]] || { echo "Missing $notes" >&2; exit 1; }
for f in fastlane/metadata/android/*/changelogs/"$code".txt; do
    (( $(wc -m < "$f") <= 500 )) || { echo "$f is over the 500 characters Play/F-Droid limit" >&2; exit 1; }
done

echo "Releasing $old_name ($old_code) -> $name ($code)"
cat "$notes"
long_notes=${long_notes:-$notes}
[[ $long_notes == "$notes" ]] || { echo "--- GitHub/Telegram notes:"; cat "$long_notes"; }
read -rp "Continue? [y/N] " ok
# Drop the copies on abort, or the next run fails the clean tree check
[[ $ok == y ]] || { rm -f "${copied[@]}"; exit 1; }
read -rp "Promote the current open testing release to production first? [y/N] " promote

if [[ -z ${KEYSTORE_PASSWORD:-} ]]; then read -rsp "Keystore password: " KEYSTORE_PASSWORD; echo; fi
if [[ -z ${KEY_PASSWORD:-} ]]; then read -rsp "Key password: " KEY_PASSWORD; echo; fi
export KEYSTORE_PASSWORD KEY_PASSWORD
ANDROID_PUBLISHER_CREDENTIALS=$(cat "$PLAY_CREDENTIALS")
export ANDROID_PUBLISHER_CREDENTIALS

sed -i "s/^\( *versionCode\) $old_code$/\1 $code/; s/^\( *versionName\) \"$old_name\"$/\1 \"$name\"/" app/build.gradle
trap 'git checkout -q app/build.gradle; rm -f "${copied[@]}"' ERR
./gradlew bundleRelease assembleRelease
trap - ERR

git add app/build.gradle "${copied[@]}"
git commit -qm "$name"
git tag -m "$name" "v$name"

# Send every translated changelog to Play, renaming the fastlane folders whose code differs from Play's
rm -rf app/src/main/play/release-notes
for f in fastlane/metadata/android/*/changelogs/"$code".txt; do
    lang=$(basename "$(dirname "$(dirname "$f")")")
    case $lang in
        cs) lang=cs-CZ ;; gl) lang=gl-ES ;; nl) lang=nl-NL ;; ta) lang=ta-IN ;;
        bs|eo|pt) continue ;; # not offered by Play
    esac
    mkdir -p "app/src/main/play/release-notes/$lang"
    cp "$f" "app/src/main/play/release-notes/$lang/default.txt"
done
# Promote first: afterwards, --from-track beta would pick the new upload
[[ $promote != y ]] || ./gradlew promoteReleaseArtifact --from-track beta --promote-track production
./gradlew publishReleaseBundle --track beta
# The API can't send changes for review: they wait in the Play Console publishing overview
overview="https://play.google.com/console/developers/5374610066447948540/app/4974646048372599885/publishing"
xdg-open "$overview" >/dev/null 2>&1 || true

git push origin "$branch" "v$name"

apk="app/build/outputs/apk/release/KISS-v$name.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
gh release create "v$name" --title "v$name" --notes-file "$long_notes" "$apk"

if [[ -n ${TELEGRAM_BOT_TOKEN:-} ]]; then
    # Strip @ from GitHub handles, Telegram would link them to unrelated Telegram users
    tg="https://api.telegram.org/bot$TELEGRAM_BOT_TOKEN"
    sent=$(curl -fsS -m 30 "$tg/sendMessage" \
        --data-urlencode chat_id="${TELEGRAM_CHAT_ID:?}" \
        --data-urlencode text="KISS $name is out on GitHub: https://github.com/Neamar/KISS/releases/tag/v$name
Play Store and F-Droid will follow in the coming days.

$(sed 's/@//g' "$long_notes")" \
        --data-urlencode link_preview_options='{"is_disabled":true}')
    message_id=$(grep -o '"message_id":[0-9]*' <<< "$sent" | head -1 | cut -d: -f2)
    # Needs the bot to be an admin allowed to pin; a failure here must not hide the review warning below
    { curl -fsS -m 30 "$tg/unpinAllChatMessages" --data-urlencode chat_id="$TELEGRAM_CHAT_ID" >/dev/null &&
      curl -fsS -m 30 "$tg/pinChatMessage" --data-urlencode chat_id="$TELEGRAM_CHAT_ID" \
        --data-urlencode message_id="$message_id" --data-urlencode disable_notification=true >/dev/null; } ||
        echo "WARNING: could not pin the Telegram message" >&2
fi

echo "WARNING! To finish the release, send the changes for review: $overview"

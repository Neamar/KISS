# Store screenshots

Two steps:

1. `capture.py` takes the raw phone screenshots from an emulator into `../graphic_templates/raw/<id>.png`.
2. `../generate_graphics.py` frames each one under its translated caption (`screenshot_<id>.txt`)
   into `../metadata/android/<locale>/images/phoneScreenshots/`, for every locale with all captions translated.
   Locales without them fall back to en-US.

Keep screenshots named `<id>.png`: F-Droid never deletes a screenshot removed from the repository
(https://gitlab.com/fdroid/fdroidserver/-/work_items/490), and Play keeps a locale's screenshots when it has none to upload.

Only step 2 is needed to change or translate a caption.

## Emulator

A rooted `google_apis` image (`google_play` images can't `adb root`), 1080x2400 at 420 dpi:

```sh
sdkmanager "system-images;android-36;google_apis;x86_64"
avdmanager create avd -n KISS_Store -k "system-images;android-36;google_apis;x86_64" -d medium_phone
emulator -avd KISS_Store -port 5600 &
adb -s emulator-5600 root
```

Install KISS, WhatsApp and Signal (official APKs, so contacts get messenger buttons),
and Arcticons (F-Droid) for the icon pack and the clock widget. No need to sign in to any of them.

The `KISS_Store` AVD already has all of this. After each emulator boot, run `adb -s emulator-5600 root` again.
To capture the current code, install a release build (debug builds are a separate `.debug` app):

```sh
./gradlew assembleRelease
apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --out kiss.apk app/build/outputs/apk/release/app-release-unsigned.apk
adb -s emulator-5600 install -r kiss.apk
```

## Wallpapers and avatars

Freepik licensed files, which can't be redistributed: they are not in this repository.
`capture.py` reads them from `design/` at the repository root (or `$KISS_WALLPAPERS`), kept out of git
(`echo /design/ >> .git/info/exclude`), avatars from its `avatars/` subfolder,
named after the contacts listed in `capture.py`. Any image works: missing avatars are skipped.

## Running

```sh
python3 capture.py setup   # once per fresh emulator: contacts, KISS as home, Gboard suggestion strip off
python3 capture.py         # every shot, or e.g. "python3 capture.py 2 4"
cd .. && python3 generate_graphics.py en-US
```

Check the result before committing: a Gboard popup or a leftover setting can sneak into a capture.

## Adding or changing a language

Add all `screenshot_1.txt` to `screenshot_7.txt` to `../metadata/android/<locale>/`, then
`python3 generate_graphics.py <locale>` from `fastlane/`. Long captions get a smaller font to stay on two lines:
check the images anyway. A locale missing one caption gets no screenshots and falls back to en-US.

## After a release with new screenshots

- F-Droid: ask its admins to delete screenshots removed from the repository (https://gitlab.com/fdroid/admin/-/work_items/377).
- Play Console: delete old screenshots of locales that no longer have any, `fastlane supply` doesn't clear them.

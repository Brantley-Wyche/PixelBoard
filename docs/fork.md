# Fork notes (Brantley-Wyche/PixelBoard)

This fork adds the Material 3 Expressive look (upstream issue #133) on top of
Akshayykadam/PixelBoard. The design is in
`docs/superpowers/specs/2026-11-09-m3-expressive-look-design.md`.

## One-time setup (already done on this PC)

- Java 21 and jadx in `%LOCALAPPDATA%\pixelboard-tools\`.
- Stock Gboard bundle at `%LOCALAPPDATA%\pixelboard-tools\input\gboard-18.6.3.apkm`
  (APKMirror, `18.6.3.1002251336-release-arm64-v8a`, the Android 10+ bundle
  with 6 splits; it must be a bundle, since voice typing needs its dictation
  split). The 18.5.3 bundle used up to PixelBoard 1.3.3 is kept next to it.
- GitHub CLI login with `read:packages`:
  `gh auth refresh -h github.com -s read:packages`
- Signing key: the old shared PixelBoard key (certificate `07E18F42…`, used by
  the official APKs up to 1.4.0), so fork builds install as updates over the
  PixelBoard already on the phone. `build-fork.sh` reads it from
  `tools/patcher-data/pixelboard.keystore` (PKCS12, alias and passwords
  `pixelboard`, not tracked by git).

  Upstream removed the key from the repo in 1.4.1 and signs official releases
  with a new private key, so official APKs and fork builds can no longer update
  each other. Backups of the key are in `%LOCALAPPDATA%\pixelboard-tools\keys\`;
  to restore it:

  ```bash
  cp "$LOCALAPPDATA/pixelboard-tools/keys/pixelboard-07E18F42.p12" tools/patcher-data/pixelboard.keystore
  ```

  This key was public in the upstream repo, so anyone could sign an APK with it.
  Moving the fork to a private key means one uninstall (losing PixelBoard's
  settings and clipboard) and should be a deliberate decision.

## Build and install

With the phone plugged in and USB debugging on:

```bash
./build-fork.sh --install
```

Without `--install` it only writes `output/PixelBoard.apk`.

## Pulling in a new upstream release

```bash
git switch main
git pull upstream main
git push origin main
git switch feat/m3-expressive-look
git merge main
./build-fork.sh --install
```

If upstream moves to a new Gboard base version, download that stock bundle,
point `INPUT_APK` in `build-fork.sh` at it (or pass its path), and add the new
obfuscated name of the top-rounded keyboard module's
`applyOutline(KeyboardViewType, View)` method to `GboardExpressiveLookPatch.kt`.
Known names: 18.5.3 `Lrbm;->s(Lqcl;Landroid/view/View;)V`,
18.6.3 `Lqvg;->t(Lpwj;Landroid/view/View;)V`. To find it, unzip `base.apk`
from the bundle, find the `classes*.dex` containing
`always_top_rounded_keyboard_for_debug`, decompile that dex with jadx, and
look for the class with that flag and a private `(KeyboardViewType, View)`
method that sets an outline provider. Until it is added, the corners still
work and the sunburst, divider and spacing are skipped.

The fork also adds **clear all unpinned clips**: long-press the trash icon in
clipboard edit mode, confirm, and every unpinned clip is deleted through Gboard's
own batch delete (so its Undo toast still works). It lives in
`GboardClipboardClearAllPatch.kt` and `GboardClipboardClearAllRuntime.java`.
The class names it hooks (`SoftKeyDef`, `ActionDef`, `ClipboardKeyboard`) are
not obfuscated, but their members are: the patch keeps one `ClearAllNames`
entry per Gboard build and skips itself when any name is missing. For a new
base version, decompile `base.apk` with jadx, start from the `-10111`
(`CLIPBOARD_BATCH_DELETE`) case in `ClipboardKeyboard`, and add a new entry.

Upstream releases also come with a "PixelBoard updates" screen in the app;
don't install from it, since it replaces this build with the official one.

## Rolling back

Backups in `%LOCALAPPDATA%\pixelboard-tools\backup\`, all with the same
signature:

- `PixelBoard-1.3.3-installed.apk`: the original official 1.3.3.
- `PixelBoard-1.3.3-expressive-18.5.3.apk`: this fork's 1.3.3 build.

Going back from Gboard 18.6.3 to an 18.5.3 build is a downgrade
(`-d`), which Gboard may not handle cleanly; prefer fixing forward.

```bash
adb install -r -d "$LOCALAPPDATA/pixelboard-tools/backup/PixelBoard-1.3.3-expressive-18.5.3.apk"
```

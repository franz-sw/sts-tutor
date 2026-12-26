---
name: release
description: |
  Cut a STS Tutor release: bump versionCode/versionName in androidApp/module.yaml, commit + push, create a draft GitHub release with curated notes, then build, upload, and publish the APK end-to-end. Only load when asked explicitly (e.g. via /release or @release).
metadata:
  opencode/autoinvoke: false
---

# Release (STS Tutor)

End-to-end release workflow for STS Tutor. It has public side effects (push, tag, release), but ask for confirmation only once, at the very beginning, and only if the next version is unclear (see §1). Once that is settled — or a version was supplied — run through every step (commit, push, draft, build, upload, publish, verify) without pausing for further confirmation.

## 0. Prerequisites

- On `master`, working tree clean except possibly the pending version bump in `androidApp/module.yaml`.
- `gh` installed and authenticated (`gh auth status`).
- Signing configured: `androidApp/keystore.properties` exists and `androidApp/module.yaml` has `signing: enabled`. Never commit real keys or credentials.
- Find the previous version: `gh release list` and `git ls-remote --tags origin`.

## 1. Determine the next version

Versioning is full SemVer `X.Y.Z` (e.g. `0.6.0`). The Android `versionName` is `X.Y.Z` without the `v`; the Git tag and GitHub release tag are `vX.Y.Z` (e.g. `v0.6.0`). Legacy releases `0.1`–`0.5` predate this scheme and are not renamed.

- If a version was passed as an argument, use it (with or without `v`; normalize to `X.Y.Z`) — the version is clear, so do not ask; proceed straight to §2.
- Otherwise the version is unclear: ask the user once, here at the beginning and nowhere else, proposing a minor bump of the latest release (`v0.5.0` → `v0.6.0`) by default. Use a patch bump for fixes only and a major bump for breaking changes, per their answer. If no previous release can be found, ask in this same single confirmation what version to cut.
- `versionCode` = previous + 1, `versionName` = the new `X.Y.Z` (no `v`), tag = `v<versionName>`.
- If `androidApp/module.yaml` already contains an uncommitted bump matching that version, reuse it; otherwise edit `versionCode`/`versionName` in `androidApp/module.yaml` and commit that file only.

## 2. Commit and push the bump

Commit message must follow the repo format (conventional, imperative, ≤ 72 chars):

```sh
git add androidApp/module.yaml
git commit -m "chore: bump app version to <version>"
git push origin master
```

The release tag (`v<versionName>`) must point at a commit that already contains the bump, so pushing first is required.

## 3. Draft the release

1. Summarize changes since the previous tag: `git log <prevTag>..HEAD --oneline` plus `--stat` as needed. Group user-facing changes under **Highlights**, non-user-facing or cosmetic ones under **Fixes & polish**, and end with the full-changelog link `https://github.com/franz-sw/sts-tutor/compare/<prevTag>...v<version>`.
2. Write the notes to a temp file (use the environment's pre-approved temp dir) including a `> Draft release — the APK will be attached before publishing.` banner. Do not pause for approval.
3. Create the draft (tag is `v<version>`; title matches the tag):

```sh
gh release create v<version> --draft --title "v<version>" --target master --notes-file <temp-notes-file>
```

## 4. Build, upload, and publish

Continue straight on without asking — build the APK, upload it, and publish in the same run:

1. Build (takes a few minutes):

```sh
.\kotlin.bat build -m androidApp
```

2. The release artifact is `build\tasks\_androidApp_buildAndroidRelease\gradle-project-release.apk`. Verify before naming — a build can be up-to-date and leave a stale APK. Use `aapt dump badging` from the Android SDK build-tools and check the package reports `versionCode='<code>' versionName='<version>'`. If it does not, rebuild instead of publishing the wrong APK.
3. Give the APK its release name, matching previous assets:

```sh
Copy-Item build\tasks\_androidApp_buildAndroidRelease\gradle-project-release.apk `
    build\tasks\_androidApp_buildAndroidRelease\sts-tutor-<version>.apk
```

4. Upload, remove the draft banner from the notes, then publish:

```sh
gh release upload v<version> build\tasks\_androidApp_buildAndroidRelease\sts-tutor-<version>.apk
gh release edit v<version> --notes-file <temp-notes-file>
gh release edit v<version> --draft=false
```

## 5. Verify

- `gh release list` shows the version as newest (no longer `Draft` after publishing).
- `gh release view v<version> --json tagName,isDraft,assets` shows the tag, `isDraft=false`, and the `sts-tutor-<version>.apk` asset.
- `git ls-remote origin refs/tags/v<version>` resolves to the bump commit from step 2.

# Releasing

A release is a tag. Consumers vendor plugins at a tag, and each consumer's nightly `toolchain-plugins-update`
workflow opens a pull request when a newer one exists.

1. In a pull request, run `scripts/changelog.sh cut X.Y.Z`, which folds the `changelog.d/` fragments into `## [Unreleased]` and moves it under a new version heading.
2. Once it merges and CI on `main` is green, tag that commit, with `<COMMIT>` its SHA and `<SUMMARY>` a one-line summary:

   ```shell
   git tag -a vX.Y.Z -m "vX.Y.Z: <SUMMARY>" <COMMIT>
   git push origin vX.Y.Z
   ```

3. Create the GitHub release from the tag, with that version's changelog section as its notes.

Tags and releases are permanent: the org blocks tag deletion and releases are immutable. A mistake gets a new patch
release, never a moved tag.

Versions follow SemVer. Before 1.0, a breaking change to a setting, a command, or the lock format bumps the minor
version.

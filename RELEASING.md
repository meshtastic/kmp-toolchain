# Releasing

A release is a tag. Consumers vendor plugins at a tag, and each consumer's nightly `toolchain-plugins-update`
workflow opens a pull request when a newer one exists.

1. Move the `## [Unreleased]` entries in `CHANGELOG.md` under a new version heading, in a pull request.
2. Once it merges and CI on `main` is green, tag that commit:

   ```sh
   git tag -a vX.Y.Z -m "vX.Y.Z: <one line>" <commit>
   git push origin vX.Y.Z
   ```

3. Create the GitHub release from the tag, with that version's changelog section as its notes.

Tags and releases are permanent: the org blocks tag deletion and releases are immutable. A mistake gets a new patch
release, never a moved tag.

Versions follow SemVer. Before 1.0, a breaking change to a setting, command or the lock format bumps the minor
version.

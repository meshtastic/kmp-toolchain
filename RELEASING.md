# Releasing

A release is a tag and its GitHub Release. Consumers vendor plugins at a tag, and each consumer's nightly
`toolchain-plugins-update` workflow opens a pull request when a newer one exists.

1. Run the **Cut a release** workflow (`cut-release.yml`). It opens or updates the `release/next` pull request, which
   folds the `changelog.d/` fragments into a new version heading in `CHANGELOG.md`. Leave the version empty to take
   the one `scripts/changelog.sh next` infers, or give one such as `0.3.0`.
2. Review and merge the pull request.
3. The **Release** workflow (`release.yml`) runs on the merge. It waits for the checks the `main` ruleset requires to
   pass on the commit that added the version, tags that commit, and makes the GitHub Release from the version's
   changelog section. The new release appears under [Releases](https://github.com/meshtastic/kmp-toolchain/releases).

When the Release workflow fails, fix the cause and dispatch it again with the version. It releases the commit that
cut that version, and skips a tag or a Release that already exists.

The tag push needs workflows write when a workflow file changed on `main` after the cut. The Release workflow takes
it from the release App when `RELEASE_APP_CLIENT_ID` is set, or else from the `TOOLCHAIN_UPDATE_TOKEN` secret, a
fine-grained token on `meshtastic` with Contents and Workflows read and write on this repo.

Tags and releases are permanent: the org blocks tag deletion and releases are immutable. A mistake gets a new patch
release, never a moved tag.

Versions follow SemVer. Before 1.0, a breaking change to a setting, a command, or the lock format bumps the minor
version.

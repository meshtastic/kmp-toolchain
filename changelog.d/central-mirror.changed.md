- `kotlin-toolchain-setup` resolves from Google's Maven Central mirror, since Maven Central answers runners with
  429; `maven-central-mirror` sets another one, or `central` turns it off. List Maven Central as a repository for
  artifacts newer than the mirror's daily sync.

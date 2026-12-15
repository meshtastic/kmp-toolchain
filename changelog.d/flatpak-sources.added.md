- `flatpak-sources` is a new plugin: `./kotlin do flatpakSources` turns the Toolchain's CLI and Maven caches into a
  flatpak-builder sources file, so a Toolchain app builds on Flathub with no network. The build uses the JDK from a
  Flatpak SDK extension through `JAVA_HOME`, so no JDK is downloaded.

- `kotlin-toolchain-build-cache-restore` deletes the npm installs a restored `build/` carries, so a dependency update
  that changes a klib's npm packages no longer fails with `pnpm install failed with exit code 1`.

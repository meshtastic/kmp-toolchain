- `abi` with `additionsAllowed` expands a dump's target aliases (`// Alias: ios => [iosArm64, iosX64]`) before
  comparing, so a declaration that gains the rest of a group is no longer reported as removed.

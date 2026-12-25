- `lint` with `ktrs: true` no longer fails now and then on Linux with `Exec failed, error: 26 (Text file busy)` when
  modules lint in parallel. It retries that start for about 2s; any other failure to start is still immediate.

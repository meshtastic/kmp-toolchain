- `lint` with `ktfmt` set runs ktfmt 0.65.1 instead of 0.64, which breaks some chained calls onto new lines and adds a
  trailing comma after a single argument on its own line. Run `./kotlin do lintFormat` after syncing.

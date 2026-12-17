- `aboutlibraries` is a new plugin: `./kotlin do aboutLibraries` writes a module's `aboutlibraries.json` from its
  runtime dependencies and their POMs, and `./kotlin check aboutlibraries` fails when the committed file differs.

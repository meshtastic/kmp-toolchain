- dokka: the sources are read against the module's JVM runtime classpath, so a type from a dependency or the
  standard library resolves and keeps its type arguments. `./kotlin do dokka` builds the module's JVM jar first.

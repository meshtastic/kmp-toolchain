- `kotlin-toolchain-test` holds each test's stdout and stderr and prints it only when the test fails, after its
  `FAILED` line, as Gradle's test logging did; `test-output: all` prints every test's output as before.

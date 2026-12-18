# Contributing to DotSpec

Thanks for helping. Bug reports, new samples, renderer fixes and ports are all welcome.

## Before you start

- For a bug, open an issue with the spec JSON, the platform and what you expected to see.
- For a change to the format (a new node, field, binding, icon or font), open an issue first.
  v1 is frozen, so format changes are collected for the next version (see SPEC.md).

## Making a change

1. Fork the repo and create a branch.
2. Make the change in every implementation it touches. The Kotlin core is the reference; the
   Swift and Rust validators must agree with it.
3. Add or update a case in `conformance/` that shows the behaviour, and a sample in `samples/`
   if it is something people will draw.
4. If you changed the Kotlin model, run `./gradlew :dotspec-core:generateJsonSchema` and commit
   the updated schema.
5. Run the tests you can:

   ```sh
   ./gradlew :dotspec-core:jvmTest
   (cd rust && cargo test)
   swift test                 # on macOS
   ./gradlew :dotspec-compose:desktopTest
   ```

   CI runs all of them, including the Android build, on every pull request.
6. Open a pull request that says what changed and why.

## Style

- Kotlin: the official Kotlin style. Swift: the Swift API Design Guidelines. Rust: `cargo fmt`.
- Keep renderers free of network calls; hosts pass weather and quotes in a device snapshot.
- Keep the libraries free of app-specific code such as accounts, storage or analytics.

## License

By contributing you agree that your contributions are licensed under the Apache License 2.0.

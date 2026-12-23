# Contributing to Habitat Companion

Thanks for helping improve Habitat Companion! Follow the conventions below so changes stay maintainable, privacy-safe, and easy to review.

## Local Development

- **JDK:** JDK 21 (project emits Java 17 bytecode)
- **Single module:** Everything lives in `:app` (`app/src/main/java/` and `app/src/main/kotlin/`).
- **Do NOT touch frozen contracts unnecessarily:**
  - `app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl`
  - `app/src/main/aidl/neth/iecal/curbox/api/ICurboxListener.aidl`
  - `app/build.gradle.kts` `signingConfigs` / `applicationId` / `namespace`

Run checks before opening a PR:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:minifyReleaseWithR8
```

## Documentation & KDoc Standard

Every phase (1B, 2, 3, and 4) must keep docs in sync with code:

1. **KDoc:** Add concise KDoc (`/** ... */`) on every new public class, object, interface, `sealed` hierarchy, `StateFlow` contract, IPC/AIDL boundary, database helper, and non-trivial function. Document intent, invariants, units, dispatchers, failure modes, and anti-cheat rules — avoid restating obvious code.
2. **Hard Truth Rule:** Only document features verified on disk under **Implemented Today**. Keep unbuilt work strictly in **Planned / Roadmap** sections.
3. **Links & Hygiene:** Verify all relative links in `README.md` and `docs/*.md` resolve, and keep personal paths, emails, API keys, OAuth client IDs, APKs, and keystores out of commits.
4. **Changelog:** Add notable user-facing or architectural changes under `Unreleased` in [docs/CHANGELOG.md](docs/CHANGELOG.md).

## Pull Requests

Use [.github/PULL_REQUEST_TEMPLATE.md](.github/PULL_REQUEST_TEMPLATE.md) and confirm tests, debug assembly, R8 minification, and doc updates pass.

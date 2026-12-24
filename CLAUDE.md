# CLAUDE.md

## Development Commands

- `pnpm build` - Clean build with linting, type checking, and compilation
- `pnpm build.dev` - Build with source maps for debugging
- `pnpm watch` - Auto-rebuild on file changes
- `pnpm lint` - Run ESLint, Prettier, and TypeScript compiler checks
- `pnpm clean` - Remove dist directory

## Tooling Preferences

- Use Serena's semantic tools for code exploration and symbol lookups:
    - `jet_brains_find_symbol` - Find symbol definitions
    - `jet_brains_find_referencing_symbols` - Find references
    - `jet_brains_get_symbols_overview` - Get symbol overviews
- Do not use TypeScript LSP for symbol lookups

## Demo Commands

The demo app is in `demo/`. Commands follow the pattern `pnpm demo.{browser|build|ios|ios.dev|android|android.dev|open.ios|open.android}`.

## Linting and Code Quality

- Strict TypeScript: explicit return types required, `any` discouraged
- Limits: 70 line functions, 270 line files, 4 params, 4 nesting levels

## Code Style

- Single quotes, no semicolons, trailing commas, 2-space indent, 80 char width
- `for...of` over `.forEach()`, prefer default exports, `node:` protocol for Node imports

## Verification

- `pnpm verify` - Run all (iOS + Android)
- `pnpm verify.ios` / `pnpm verify.android`

## Tests

The suite in `demo/src/tests/` calls the plugin's public API inside the demo app. `scripts/run-tests.mjs` builds the demo with `VITE_RUN_TESTS=true`, which shows the test page in place of the demo, then installs and launches it and reads the results from the console.

- `pnpm test` - Run on all three platforms
- `pnpm test.web` - Needs a Chromium-based browser, or its path in `CHROME_PATH`
- `pnpm test.ios` - Needs a booted simulator
- `pnpm test.android` - Needs a running emulator; physical devices are ignored. Also runs the instrumented tests in `android/src/androidTest`, which cover moving items from the earlier SharedPreferences format. `android/src/testFixtures` writes items in that format for both those tests and the demo suite's upgrade case

A run leaves the test build in `demo/dist`, in the native projects and on the simulator or emulator. `pnpm demo.ios` and `pnpm demo.android` rebuild the demo.

## Architecture

Capacitor 9+ plugin providing secure storage: iOS keychain, Android KeyStore, web localStorage. Supports iCloud sync (iOS), multiple data types, and configurable key prefixes.

- **TypeScript**: `src/` — `index.ts` (exports), `definitions.ts` (API types), `native.ts` (native proxy), `web.ts` (web impl), `base.ts` (shared)
- **iOS**: `ios/Sources/SecureStoragePlugin/Plugin.swift` — SPM (`Package.swift` at root). The Capacitor CLI writes its `capacitor-ios` path, which the committed `demo/ios/App/CapApp-SPM/symlinks/capacitor-ios` symlink resolves
- **Android**: `android/src/main/java/com/aparajita/capacitor/securestorage/` — `SecureStorage.java` (plugin methods), `EncryptedStore.java` (the encrypted file), `GcmKey.java` (a KeyStore key), `LegacyStore.java` (moves items from the earlier SharedPreferences format)
- **Build output**: `dist/esm/` (also bundled to CJS/UMD via Rollup)

## Git Workflow

Git Flow: `main` is release-only, `develop` is the primary development branch. Feature branches from `develop`, merge back to `develop`, then `develop` to `main` for release.

- Never commit directly to `main`
- `pnpm release` handles versioning, tagging, and publishing (from `main`)

# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What This Project Is

Acode is a full-featured code editor for Android, built as a Cordova application. The web layer (HTML/JS/CSS compiled via rspack) runs inside a WebView; native Android capabilities are exposed through a suite of Cordova plugins bundled under `src/plugins/`. Actual APK builds require the full Android SDK toolchain inside Docker/DevContainer.

## Commands

### Code quality (no Android toolchain needed)
```bash
npm run check        # Biome lint + format + import organization (run before committing)
npm run lint         # Biome lint only
npm run format       # Biome format only
npm run typecheck    # TypeScript type check (tsc --noEmit)
npm test             # Vitest unit tests
npm run test:watch   # Vitest in watch mode
```

### Run a single test file
```bash
npx vitest run tests/unit/url.test.js
```

### Translation strings
```bash
npm run lang add       # Add a new string key to all languages
npm run lang remove    # Remove a string key
npm run lang search    # Search for a string key
npm run lang update    # Update a string across languages
```

### Full APK build (requires Android SDK in Docker/DevContainer)
```bash
npm run setup                    # First-time: installs Cordova, adds Android platform
npm run build paid dev apk       # Debug APK (most common)
npm run build paid prod apk      # Release APK
npm run build paid dev apk fdroid # F-Droid flavor (strips IAP + proot plugins)
```
Output lands at `platforms/android/app/build/outputs/apk/debug/app-debug.apk`.

### Hot-reload development (device connected over USB)
```bash
npm run dev          # Starts rspack --watch + HTTP server + cordova run android
npm run dev:android  # Same, explicit android target
```
The app loads `boot.js` from APK assets; `boot.js` detects `DEV_MODE` and fetches the live `main.js`/`main.css` from the dev server over HTTP, reconnecting via WebSocket for live reload on recompile.

## Architecture

### Build pipeline
rspack (not webpack) bundles `src/` into `www/build/`. Multiple entry points are produced: `main`, `boot`, `console`, `consoleWorker`, `searchInFilesWorker`, `searchIndexWorker`, and four LSP web workers (`htmlLspWorker`, `cssLspWorker`, `jsonLspWorker`, `typescriptLspWorker`). Cordova then packages `www/` into the APK.

**JSX in `.js` and `.ts` files** is not React JSX — it compiles to `html-tag-js` `tag()` calls via a custom Babel loader (`utils/custom-loaders/html-tag-jsx-loader.js`). Import `tag` from `"html-tag-js"` when creating DOM elements imperatively; in JSX the import is injected automatically.

**Module resolution**: both rspack and vitest resolve bare imports like `"lib/settings"` or `"utils/Url"` relative to `src/`, so no `../` chains are needed within the source tree.

**CSS**: `.m.scss` files are inlined as strings (for scoped component styles). Regular `.scss` / `.css` go through `CssExtractRspackPlugin` into `main.css`.

### Core runtime globals
Several values are injected at Cordova startup and available as global constants (declared in `src/index.d.ts`):
- `ASSETS_DIRECTORY`, `DATA_STORAGE`, `CACHE_STORAGE`, `PLUGIN_DIR`, `KEYBINDING_FILE` — filesystem paths
- `ANDROID_SDK_INT`, `DOES_SUPPORT_THEME` — device capabilities
- `acode` — the plugin/module registry object (instance of `src/lib/acode.js`)
- `editorManager` — the singleton managing all open files and the CodeMirror view

### Editor layer (`src/cm/`)
The editor is CodeMirror 6. `src/lib/editorManager.js` is the central singleton that owns the `EditorView`, manages open files, and wires together all extensions. Key files:
- `cm/baseExtensions.ts` — extensions active in every editor state
- `cm/mainEditorExtensions.ts` — factory that assembles the full extension set for the main editor
- `cm/modelist.ts` — language mode registry; plugins register modes via `addMode()`
- `cm/commandRegistry.js` — keybinding and command system; plugins register commands via `registerExternalCommand()`
- `cm/lsp/` — full LSP client implementation, including per-language web workers (`cm/lsp/workers/`), server registry, runtime installation, diagnostics, hover, completion, inlay hints, and document colors

### File management (`src/lib/`)
- `editorFile.js` — `EditorFile` class: one instance per open tab, holds CodeMirror `EditorState`, file URL, unsaved-change tracking, and tab DOM
- `editorManager.js` — owns the single `EditorView`, switches `EditorState` between `EditorFile` instances on tab change
- `fileSessionPersistence.js` — saves/restores open tabs across app restarts
- `openFolder.js` — manages workspace folders shown in the file-tree sidebar
- `fileList.js` — in-memory list of all open `EditorFile` instances

### File system abstraction (`src/fileSystem/`)
`fsOperation(...url)` returns a uniform `FileSystem` object regardless of whether the URL points to a local Android file, an FTP server, or SFTP. The dispatcher in `fileSystem/index.js` selects the right backend (`internalFs`, `externalFs`, `ftp`, `sftp`) from the URL scheme.

### Plugin system
Plugins are loaded at runtime from `PLUGIN_DIR` by `src/lib/loadPlugin.js`. Each plugin ships a `plugin.json` manifest and a `main.js` entry. The `acode` global (class in `src/lib/acode.js`) is the plugin API surface — it exposes CodeMirror APIs, UI components, dialogs, file system, settings, and the command/mode/theme registries. Plugins call `acode.define(moduleId, value)` to expose their own modules and `acode.require(moduleId)` to consume others.

### UI components (`src/components/`, `src/dialogs/`)
Component modules export factory functions (not classes). Dialogs (`alert`, `confirm`, `prompt`, `select`, `multiPrompt`) are promise-based. The sidebar (`components/sidebar/`) hosts "sidebar apps" registered via `sidebarApps.add()`; built-in apps live in `src/sidebarApps/`.

### Navigation / back-button model (`src/lib/actionStack.js`)
Android back-button behavior is managed by a stack of `{ id, action }` entries. UI that opens a "layer" (page, dialog, sidebar panel) pushes an entry; the back button calls `pop()` which invokes the top entry's `action`. This replaces router-level navigation.

### Settings (`src/lib/settings.js`)
A singleton `appSettings` class persists user preferences to `DATA_STORAGE`. It fires `update`, `update:after`, and `reset` events. `src/lib/applySettings.js` translates setting changes into live editor reconfigurations.

### Themes (`src/theme/`, `src/cm/themes/`)
App UI themes are CSS-variable–based objects built with `ThemeBuilder` (`src/theme/builder.js`). Editor syntax themes are CodeMirror `Extension` objects in `src/cm/themes/`. Both are registered through `acode.define("themes", ...)` and can be added by plugins.

### Testing
Unit tests live in `tests/unit/` and run with Vitest. `src/test/` is a separate on-device test harness that runs inside the WebView (it depends on Cordova globals) — **do not run it with Vitest**.

## Code Style
- Formatter: Biome with **tabs** for indentation
- Run `npm run check` before committing; CI enforces `biome ci`
- Commit messages follow conventional commits: `feat:`, `fix:`, `docs:`, `refactor:`, etc.
- Biome linting applies only to `src/**/*.js`, `utils/**/*.js`, and `src/lang/**/*.json`; TypeScript files use `tsc` for type checking but are not currently Biome-linted

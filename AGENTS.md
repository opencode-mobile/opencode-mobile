# opencode-mobile Agent Guide

`opencode-mobile` contains native iOS and Android apps that remotely control
opencode sessions through an opencode server.

The implementations live under `android/` (Kotlin, Jetpack Compose, Material 3)
and `ios/OpenCode Mobile/` (SwiftUI). The iOS and Android apps, API generation,
CI, and private release distribution are active. Product vocabulary lives in
`CONTEXT.md`.

## Two Apps In This Repo

- **OpenCode Mobile**, the store app: `android/app/` (Gradle module `:app`)
  and `ios/OpenCode Mobile/OpenCode Mobile/` (`OpenCode Mobile.xcodeproj`).
  `play-listing/`, `release-notes/`, and the store release workflows belong
  to it.
- **Hex Code**, an experimental voice-first app. "Hex Code", "hexcode", and
  "Hex" all mean this app. Start with `hexcode/README.md` and
  `hexcode/AGENTS.md`. Its code is in `android/hexcode/` and
  `ios/OpenCode Mobile/Hex Code/` (own `Hex Code.xcodeproj` next to it). It
  ships only to Firebase App Distribution tester groups through
  `.github/workflows/hexcode-app-distribution.yml`, never to the stores.
- Both apps share the network and data layer in `android/opencode-kit/` and
  `ios/OpenCodeKit/`, and the on-device voice engine in `shared/voice-engine/`
  (Gradle module `:voice-engine`, Swift package `VoiceEngineKit`). A change
  there affects both apps; build and test both.
- The rules in this file apply to both apps unless `hexcode/AGENTS.md` says
  otherwise.

## Public Repository And Sensitive Data

This is an open-source project (GPL-3.0, see `LICENSE`). Treat everything you
write anywhere in it as public and permanent, even while the repository is
private: files, commit messages, branch and tag names, issues, pull requests,
comments, review threads, CI logs, release notes, and attached screenshots,
logs, or videos. Git history and edited issue text keep old versions, so
deleting something later does not undo a leak.

- Never put any of these in a commit, branch, issue, pull request, comment, CI
  log, or attachment:
  - Secrets: passwords, API keys, tokens, signing keys, keystores,
    certificates, provisioning profiles, `.env` files, Firebase config
    (`google-services.json`, `GoogleService-Info.plist`), or CI secret values.
  - Real connection details: server URLs, hostnames, IP addresses, Tailscale
    or tunnel names, pairing QR payloads, or opencode server passwords.
  - Personal or private data: real names other than public GitHub handles,
    email addresses, phone numbers, home paths such as `/Users/<name>`,
    machine or device names, and content from real opencode sessions
    (prompts, code, file trees, transcripts).
  - Private infrastructure and context: hostnames and addresses of
    self-hosted runners and private servers (workflow runner labels are
    fine), artifact or prototype server URLs, LAN or Tailscale links, links
    to private trackers, chats, or documents, and anything about an employer
    or client.
- Use obvious placeholders in code, tests, fixtures, docs, and examples:
  `example.com` hosts, documentation IP ranges (`192.0.2.0/24`,
  `198.51.100.0/24`, `203.0.113.0/24`), paths like `/Users/example/project`,
  and passwords like `test-password`. When a test needs a LAN or Tailscale
  address, use a round one such as `192.168.1.2`, `10.0.0.1`, or
  `100.64.0.3` and a tailnet like `tail1234.ts.net`, never one copied from a
  real network. Take demo content from the scenario harness or committed
  fixtures, never from a real session.
- Check every screenshot, recording, and log before you commit or attach it.
  Status bars, notifications, session lists, file paths, and server URLs leak
  easily. Capture against seeded fixture servers; recapture rather than crop
  when a real value is visible.
- Stage explicit paths instead of `git add -A` or `git add .`; this checkout
  often holds local-only files (agent config, prototypes, notes, research).
  Before every commit and push, read the staged diff for the items above and
  run `gitleaks git --pre-commit --staged` when gitleaks is installed. The
  Secret Scan workflow runs the same check on every pull request and push to
  `main`; allowlist a false positive in `.gitleaks.toml` only for fake test
  values, never to get a real secret through.
- Do not commit machine-local agent or editor config (`.mcp.json`,
  `.claude/launch.json`, `*.local.*` settings, personal skill paths) unless
  the user asks for a shared version with no personal values in it.
- In GitHub Actions, read secrets only from Actions secrets. Never echo them,
  write them to files that get uploaded, or add them to workflow YAML.
- Security vulnerabilities go through private reporting (`SECURITY.md`),
  never a public issue, pull request title, or commit message that describes
  the exploit. Draft the report for the user instead of filing it.
- If you find or cause a leak, stop before pushing and tell the user what and
  where. Once pushed, assume the value is compromised: it needs rotation, and
  a follow-up commit does not remove it. Rewriting history or force-pushing
  is the user's decision.

## Product Direction

- Maintain native mobile clients for opencode.
- Use the headless opencode server API as the primary integration surface.
  `/tui/*` endpoints are optional compatibility for a user who already has the
  terminal UI running.
- The opencode server normally runs on the user's development machine. Keep
  the design open to user-managed LAN, VPN, HTTPS, self-hosted, or tunneled
  access.

## Native App Architecture

- SwiftUI on iOS; Kotlin with Jetpack Compose and Material 3 on Android. Keep
  the architecture conceptually aligned across platforms, implemented
  separately with each platform's native tools.
- Generated API clients stay behind a small domain adapter. Feature code uses
  mobile product terms, not raw generated server schemas.
- Feature UI state goes through a Screen Model: one immutable UI state plus
  explicit user actions. SwiftUI Observation and MainActor async tasks on iOS;
  ViewModel, StateFlow, and coroutines on Android.
- Connection Profile secrets live in iOS Keychain and Android Keystore-backed
  storage. SwiftData and Room are the default structured persistence choices.

## Code Practices

Strong defaults for new and changed code on both platforms. Follow them
unless a case clearly calls for something else; then take the exception
deliberately, keep it narrow, and say why in a comment or the pull request.

- **Failures surface.** Prefer to handle an error, return it to the caller,
  or log it. A fallback value fits where the failure is expected and little
  is lost by it.
- **Cancellation propagates.** Cancelled work should stop and be reported as
  cancelled, separately from errors.
- **The creator releases.** Whatever creates a long-lived resource normally
  owns its lifetime and releases it at a defined point. Give caches and
  stores a bound.
- **Fix the cause where it starts.** Handle a failure in the code that owns
  the operation first. Keep a process-wide mechanism narrow, passing on what
  it does not own.
- **Platforms and apps stay in parity.** A rule, safety check, limit, or
  behaviour on one platform or app should hold on the others, behind shared
  kit code where practical. Record a deliberate gap in the issue.
- **Private data stays on the device.** Logs, backups, analytics, and
  exports should carry identifiers, with user and server content left out.
- **The compiler checks concurrency.** Prefer structured, scoped constructs
  the compiler or runtime can verify for shared state, and keep blocking
  work off the main thread.
- **Checks are deterministic.** Tests should wait on signals and injected
  clocks. Treat new lint and analysis warnings as things to fix.
- **Units stay small.** Aim for functions, views, and Screen Models that do
  one job and can be tested alone. Consider splitting a large unit before
  adding to it.

## Diagnostic Logging

Users export the diagnostic log (Settings) to report bugs; write each line
so an export can answer "what did the user do, what did the app decide, and
why". Lines go through `DiagnosticLog` in `opencode-kit` (`OpenCodeKit` on
iOS); info and above land in the export, debug does not. Read the
`diagnostic-logging` skill before adding or changing log lines.

- **Actions log start and outcome.** Every user-initiated mutation logs
  `start`, then `success`, `failed`, or `cancelled`. An action, gesture, or
  sheet that ends with no effect logs `skipped reason=<token>`.
- **Gates log their decision.** Capability probes log every feature they
  found and why a read failed; code that hides or shows UI on a capability
  or state logs the inputs.
- **Identifiers only.** Session, message, part, request, and profile IDs.
  No titles, prompts, file paths, directories, URLs, hosts, or error text
  from the server.
- **Info is for events, not frames.** Work that repeats per frame, token,
  SSE delta, or render pass logs at debug, or as one summary line.
- **Same event on both platforms.** iOS and Android log the same event
  string, keys, and area for the same behaviour.

## Xcode And Simulator Tooling

Which Xcode tooling is available depends on the harness (Xcode's MCP bridge,
`XcodeBuildMCP` configured in `.xcodebuildmcp/config.yaml`, a harness
simulator tool, or plain `xcodebuild`). Use what the session provides; do not
assume another exists. Xcode's own bridge operates on the workspace open in
Xcode, so make sure the intended project is open before using it. Build, test,
and source-edit actions through these tools are project mutations: keep them
within the requested scope and report results.

The macOS machine is also the CI runner, so devices are borrowed, never kept:
run simulator and emulator work through `scripts/with-device.sh ios|android --
<command>`, which shares one agent device per platform, takes turns with other
agents, runs at background priority, and shuts the device down afterwards.

Measured device geometry for unusual form factors (iPhone Duo poses, safe
areas, status column, fold, system bars, simulator pose control) lives in
`docs/devices/`; use it for layouts and prototypes instead of re-measuring.

## Design System And Feature Workflow

- One conceptual Design System for both platforms: shared semantic meaning,
  platform-specific SwiftUI and Material 3 mappings.
- Public design-system component APIs are variant-first and state-aware. Do
  not expose raw hex colors, one-off typography, arbitrary gradients, or
  ad-hoc radius overrides as public customization.
- Feature UI follows the component-first order: use an existing Component
  Collection primitive; otherwise add or extend a reusable component through
  the design-system workflow before composing the screen; use feature-local
  custom UI only when neither fits.
- Feature work proceeds as a synchronized Feature Slice across both apps.
- On iOS, do not place design-system list components (OpenCodeListItem, etc.)
  inside SwiftUI `List`. They carry their own padding, background, and tap
  handling. Use `ScrollView` + `VStack` with manual section headers.

## Translations

- OpenCode Mobile ships in the 56 languages of `scripts/l10n/languages.mjs` on both
  platforms ([docs/translating.md](docs/translating.md)). After adding or changing English
  text, run `node scripts/translate.mjs all`, then `node scripts/check-translations.mjs`;
  String Checks fails on missing, stale or broken translations.
- Give short or ambiguous strings and every placeholder a context note (a comment above the
  Android string, the catalog comment on iOS): the translator reads it.

## API Assumptions

- Support **both** server protocols on every Connection Profile: classic
  unprefixed **v1** and `/api/*` **v2**. Detect `v1` | `v2` on connect. Do not
  remove, skip, or "v2-only" a repository, remote, event path, or test matrix
  while adding the other protocol.
- Route protocol differences behind remotes and domain adapters. Feature UI and
  Screen Models stay on product types, not wire schemas or a v1/v2 UI fork.
- Live Session Chat **UX** tracks official TUI v2 (`GET /api/event` on opencode
  `origin/beta`). That is the live *shape* spec, not permission to drop v1.
- **Both** protocols must deliver relevant live events over SSE (session
  lifecycle, message/part updates, status, permissions, questions, not just
  heartbeats) so home and Session Chat update without waiting on REST poll.
  REST is the reconnect / history authority, not a substitute for missing SSE.
- v1 event paths: `GET /global/event` **and** instance `GET /event`
  (directory-scoped). Official desktop uses `/global/event`; instance `/event`
  is the bus that carries `session.created`, `message.*`, and the rest. v2:
  `GET /api/event`.
- The opencode OpenAPI 3.1 spec at `/doc` (v2: `/openapi.json`) is the contract.
- Check the server health endpoint before treating a Connection Profile as
  usable.
- Use server-sent events only while the app is foregrounded; refresh on
  reconnect rather than promising background synchronization.

## Security Assumptions

- Require `OPENCODE_SERVER_PASSWORD` for supported use. Default Basic Auth
  username is `opencode` unless `OPENCODE_SERVER_USERNAME` is configured.
- Store credentials in iOS Keychain and Android Keystore.
- Do not document plain public HTTP exposure as safe. Users are responsible for
  trusted transport such as LAN, VPN, HTTPS, or a tunnel.

## Issues, Branches, Documentation

- Issues are GitHub issues on `opencode-mobile/opencode-mobile`; use `gh`. The
  issue owns scope, acceptance criteria, plans, status, remaining work, and
  temporary iOS/Android gaps. Code and tests own implemented behavior; git and
  pull requests own shipped history.
- Do not create or update repository documentation during implementation
  unless the user explicitly asks for it. `docs/` holds stable reference
  material, not feature ledgers, progress logs, ticket plans, research dumps,
  generated reports, or prototypes. `CONTEXT.md` stays limited to product
  vocabulary.
- Ticket-backed branches: `feature/<number>-<short-slug>`, or
  `feature/ope-<number>-<short-slug>` when the issue title starts with
  `OPE-<number>:`. Use `fix/` instead of `feature/` for bug tickets. Slug is
  lowercase ASCII with single hyphens; whole name at most 80 characters.
- A pull request that finishes an issue says `Fixes #<number>` in its body so
  merging closes the issue; a bare `#<number>` only links it. Use the bare form
  while work on the issue stays open, and switch to `Fixes` before marking the
  pull request ready once it finishes the issue.
- A pull request that changes what users see carries screenshot evidence for
  each affected platform, attached on GitHub with `gh` (see Pull Request
  Evidence), never a link to the artifact server or another private host, and
  never a branch. Capture it while verifying, not afterwards. A pull request
  with nothing visible says "No UI change" under Checks.

## Pull Request Evidence

- Show a change working when the diff and tests alone do not let a reviewer
  judge it. Skip evidence for refactors, test-only, CI, and tooling changes,
  and say so under Checks.
- Match the evidence to the change:
  - How a screen or component looks: throwaway snapshot tests through
    `publish-ui-snapshots`. No server needed.
  - Behavior, flows, or anything that touches the server API or live events:
    the real app against a real server through `scenario-harness`, shown as
    screenshots, a short GIF, or a request/event trace.
- Cover both platforms. Name what was not checked under Risks / Follow-ups.
- Save each verification screenshot as `ios-NN-<step>.png` /
  `android-NN-<step>.png` as you go. Resize them to at most 1000 px with
  `sips -Z 1000` first.
- Push evidence as a pull request comment with the latest `gh` CLI, never a
  branch:
  - Use `gh` 2.102 or newer. The `gh` first on `PATH` can be older; call
    `$(brew --prefix)/bin/gh` and check that `gh pr comment --help` lists
    `--attach`.
  - Write a Markdown table in a scratch `--body-file` that references the
    files as `![alt](./ios-NN-<step>.png)`.
  - Pass every file with its own `--attach` flag. A reference in the body
    alone posts the literal `./` path as a broken image:

    ```bash
    "$(brew --prefix)/bin/gh" pr comment <pr> --body-file evidence.md \
      --attach ./ios-01-<step>.png --attach ./android-01-<step>.png
    ```

  - `gh` uploads each file and rewrites its reference to a GitHub
    `user-attachments` URL. Check that the posted comment shows those URLs;
    fix a broken one with `gh pr comment <pr> --edit-last --body-file
    evidence.md --attach …`.
  - Use `gh issue comment` when there is no pull request yet.
  - Never push an `evidence/` branch, commit evidence to a feature branch, or
    link images from a branch (`blob/<branch>/…?raw=true`). If the upload
    fails, say so in the pull request instead.
- Capture only harness or mock data: no real passwords or personal
  transcripts.

## Skills

Shared skills live under `.agents/skills/<name>/SKILL.md` and are the only
place to add or edit one. `.cursor/skills`, `.claude/skills`, and `CLAUDE.md`
are symlinks; restore them with `./scripts/sync-agent-links.sh` if missing.

## Cursor Cloud (Linux VM)

- `.cursor/Dockerfile` is the source of truth for the dev image (JDK 17, Node
  22, Android SDK at `/opt/android-sdk`). Change the toolchain by editing it,
  not a snapshot. The install step runs `npm install` and regenerates
  `android/local.properties`.
- Only the Android app and `scripts/` Node tooling run on Linux. iOS needs
  macOS + Xcode; use the macOS GitHub Actions workflows.
- No KVM, so no emulator, `./run-android.sh`, or `connectedDebugAndroidTest`.
  Validate with `./gradlew :app:assembleDebug` plus the JVM unit-test suites.
- `ktlintCheck` currently reports violations; Android Checks soft-fails that
  step. Android Lint (`lintDebug`) and unit tests hard-fail: a lint error
  fails the check, warnings do not. That is not an environment problem. A few coroutine-timing tests (`SessionChatViewModelTest`,
  `ConnectionProfileStoreTest`) are flaky; re-run or run the class alone.
- `shared/markdown-core` is a separate Gradle module rooted at
  `/workspace/shared/markdown-core`, not under `android/`.

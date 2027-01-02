---
name: diagnostic-logging
description: "Diagnostic logging: use when adding or changing DiagnosticLog lines, reviewing a change for log coverage, or when an exported diagnostic log could not explain a bug."
---

# Diagnostic logging

The rules are in `AGENTS.md` **Diagnostic Logging**; this is the reference
behind them. The test for every line: could someone holding only the export
tell what the user did, what the app decided, and why, without learning
anything private?

## Facility

| | Android | iOS |
|---|---|---|
| Logger | `DiagnosticLog` (`opencode-kit`, `domain/diagnostic`); `DiagnosticLogger` where Hilt injects | `DiagnosticLog` (`OpenCodeKit/Domain/Diagnostic`); `OpenCodeLog.<category>` forwards to it |
| Areas | `DiagnosticLogArea` in `DiagnosticLogBuffer.kt` | `DiagnosticLogArea` in `DiagnosticLogBuffer.swift` |
| Export | info, warning, error; last 60 minutes, 10 000-line soft cap | same |
| Debug | logcat in debug builds only | unified log only |

Both redact credential shapes and cut lines at 500 characters. Redaction is
a safety net for secrets; keeping content out is the caller's job. Pass a
caught error as the logger's `throwable` / `error:` argument: it appends
`cause=` with the error's type or case, the HTTP status, or a system error's
`domain:code`, and the errors under it (`cause=MessageError.transport <-
NSURLErrorDomain:-1004`). It never reads the message. Where the logger takes
no error, write `DiagnosticLogCause.summarize(error)` into the line. An error
whose type does not say why it happened implements `LogSafeCause` with a fixed
token or a status; on Android that includes every HTTP error type.

## Area

Pick by the product concept, not the file the code lives in:

- `connection`: Connection Profiles, switching, health, protocol detection,
  capability probes, API failures.
- `sse`: event stream lifecycle, reconnects, resyncs.
- `session`: session lifecycle and list membership on Home: create, rename,
  fork, archive, delete, Recents removal and return, status stores.
- `chat`: inside Session Chat: bind, send, abort, timeline load, composer.
- `permission`, `question`: requests shown, answered, failed.
- `push`: registration and delivery.
- `system` (Android) / `external` (iOS): hand-offs to the system. Converge on
  one name when touching either.
- `ui`: how the app draws, whatever screen it is on: the theme and the design
  system underneath.
- `hang`: the main-thread watchdog only.

A new area goes into both enums in the same change, with the same wire value.

## Message format

`<subject> <event> key=value ...`, lowercase, values as single tokens with no
spaces, booleans as `1`/`0`:

```text
archive start session=ses_123
archive failed session=ses_123 cause=SessionError.Http: HTTP 500
recents remove skipped session=ses_123 reason=not-listed
v2 features profile=<profile-id> version=2.2.0 archive=1 turnDiff=1 generate=0 shells=1 upload=unread
session sheet open session=ses_123 archive=0 recents=remove
```

- Outcome words: `start`, `success`, `failed`, `cancelled`, `rejected` (the
  server said no), `skipped reason=<token>` (the app chose to do nothing).
- `reason` is a fixed token from the code (`not-listed`, `in-flight`,
  `unsupported`, `other-profile`), never free text.
- Use the same subject, event, and keys on iOS and Android, so one grep works
  on either export.

## Levels

- **error**: an operation the user asked for failed and the app cannot
  recover it, or data was lost.
- **warning**: a failure the app handled (fallback, retry, hidden feature),
  an unexpected server reply, a store that could not read or write.
- **info**: user actions and their outcomes, state transitions that change
  what is on screen, capability decisions, connection and stream lifecycle.
- **debug**: anything that can repeat many times a second (per frame, token,
  SSE delta, render or prepare pass, per HTTP request that succeeded) and
  developer detail. Not exported.

Keep a cancellation out of `failed`: catch `CancellationException` /
`CancellationError` first, log `cancelled` at info, and rethrow. Kotlin
`runCatching` also catches cancellation, so check for it in `onFailure`.

## What to log

- **User actions.** `start` with the target IDs when the action begins, one
  outcome line when it ends. Undo is its own action.
- **Silent no-ops.** Every early return in a user action (`?: return`,
  `guard ... else { return }`) logs `skipped reason=`. A gesture that ends
  without acting (a swipe that springs back, a sheet dismissed without a
  choice) logs its outcome once, when it ends. Design-system components stay
  log-free: they report the outcome to the caller, and the Screen Model logs it.
- **Capability decisions.** A probe logs one line with every flag it read,
  plus the server version; a failed read logs `failed` with the cause and
  what stays hidden. The code that builds a menu or sheet from capabilities
  logs which gated entries it showed.
- **Hidden or shown state.** A transition that removes, hides, restores, or
  reveals something the user sees (a row leaving Recents, a banner, an empty
  state) logs the transition and its trigger (`trigger=user|undo|open|reconcile`).
- **Lifecycle.** Connect, switch, bind, foreground, reconnect: once per
  transition.

## Privacy

Allowed: server IDs (session, message, part, request, project), Connection
Profile IDs, counts, durations, HTTP status, protocol (`v1`/`v2`), server
version, enum and capability values, error type names.

Left out: session titles, prompts, message or tool text, file paths and
directories, worktree names, branch names, URLs, hosts and IPs, usernames,
and server error bodies. Interpolating `error.message` /
`localizedDescription` / `String(describing: error)` can carry a URL, a path
or the server's words; pass the error to the logger instead.

To refer to a directory, log the session or project ID it belongs to. When
only the directory identifies the target, log `DiagnosticLogPath.token(path)`:
a short hash salted per install (`dir-1a2b3c4d`), the same on every line about
that directory. A key built from a directory has a `logKey` with the token in
it (`SseSubscribeTargets`, `HomeProject`); log that, never the key.

## Volume

The export holds an hour. A line belongs at info only if it fires on a user
action, a state change, or the end of an operation. For repeating work:

- log on change rather than every pass (compare with the last logged value);
- log one summary at the end (`timeline ready session=… messages=… ms=…`);
- log a slow pass at info only above a threshold (`ms>=50`), the rest at debug.

## Review checklist

For each change, report per platform:

- every new user action has `start` and an outcome, and each early return a
  `skipped reason=`;
- every new capability or state gate logs its decision;
- no line carries a title, prompt, path, directory, URL, or host;
- no new info line fires per frame, token, delta, or render;
- the iOS and Android lines match in area, subject, event, and keys.

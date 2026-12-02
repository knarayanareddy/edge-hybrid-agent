# Review follow-up and Mika integration boundary

Baseline: edge-hybrid-agent ef12f7c; Mika d998e0f80a7384f23b32db9fc51de10285125843. This is not a production certification.

## Changes and remaining work

* The developer dashboard binds to loopback; status no longer returns the remote URL, raw log tail, or raw gate critique, and no longer grants wildcard CORS. Host validation for the status endpoint limits DNS-rebinding exposure. This is not authentication against local processes: don't run it on a shared or untrusted host. Stop the server to disable it; it is not included in the APK.
* The Python SQLite simulation now exercises a parent-only delete with foreign keys enabled. The Android instrumentation test independently tests the actual Room DAO and schema. Run `./gradlew :app:connectedDebugAndroidTest` on API 34 or later. A test failure blocks CI/release; investigate, rather than dropping the assertion.
* `python3 test_tools_network.py` uses local fixtures; `python3 test_tools_network.py --live` is an optional third-party smoke test. These are simulations, not tests of Kotlin's HTTP parsing. Run `python3 -m unittest discover -s tests`, `python3 test_tool_schemas.py`, and `python3 test_sessions_and_sandbox.py` as well.
* Scheduled recipes are not executed automatically; the runner returns unavailable instead of reporting success, and Run Now is disabled. Implementing durable scheduling, retries, background execution, result delivery and confirmation is still required. Existing saved recipes are retained.
* Local inference/fallback and live RAG are not implemented; labels now reflect that. The Android CI instrumentation job is required and release notes no longer claim a fixed test count. Verify job evidence before release.
* Compose sources are under `app/src/main/java/com/edgehybrid/agent/ui/`. Accessibility, contrast, focus order, and actual device behavior have not been validated. The UI review and independent acceptance in PR #1 remain open.

## Mika integration status

`ScreenObservationPort` is a narrow seam used by the existing screen-reading tool, with a foreground accessibility adapter. The prototype also incorporates Mika’s unmodified `Untrusted.kt` at the model boundary for `get_screen_elements`: the resulting screen data is tagged as untrusted and the system prompt explains the tags. The normal tool gateway and approval flow remain in control. This is not a security guarantee against prompt injection. Mika’s Apache license and notice are included in APK assets. No virtual display, helper, or Mika task runtime is integrated, and no additional permission is introduced.

Before shipping a Mika-backed adapter: pin and audit the upstream source and transitive licenses; map Android dependencies and build compatibility; design a lifecycle-managed helper and virtual-display backend with explicit setup, availability and cancellation; keep all actions routed through the existing tool/approval path; validate foreground and background behavior, secure windows, OEM support and user takeover on physical devices. Do not advertise virtual-screen automation until these checks pass. Mika is Apache-2.0: preserve applicable license and NOTICE information if code is later incorporated.

## Release and recovery

Review owners must decide dashboard release boundary and acceptance criteria. On regression, stop the dashboard or revert the smallest offending change; disable scheduled UI rather than reporting success. For Android rollback, retain the previous signed APK and verified database backup; test install/restore on a representative device before release. No complete restore procedure or independently validated recovery exists yet, so recovery remains an explicit release blocker. Do not interpret the checks above as independent acceptance.

## Verification status (current branch)

The offline Python checks and `git diff --check` pass locally. Android verification attempted via `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon` but cannot start: this environment has no Java or Android SDK. Instrumentation and the new Kotlin tests are therefore unexecuted. Before accepting this work, run that command and `./gradlew :app:connectedDebugAndroidTest` in Android CI/on an API 34+ device. The Mika change is only an untrusted-content envelope, not a Mika phone-control backend.

An experimental same-device Mika MCP companion route is now implemented; it relies on a separate Mika installation rather than embedding the helper. See [setup, limitations and approval boundary](MIKA_COMPANION.md). It has not yet been tested against a running Mika instance.

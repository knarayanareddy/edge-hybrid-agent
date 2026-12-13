# Benchmarks — Galaxy S23 Ultra baseline

Roadmap step 0.5 / P10.1: every later phase must not regress these numbers.
Fill in **on the physical device** (this file is a template; the sandbox has no phone).

Device under test:

| Field | Value |
| --- | --- |
| Model number | SM-S918B / SM-S918B/U / … |
| RAM variant | 8 GB or 12 GB (`adb shell cat /proc/meminfo \| head -1`) |
| SoC | expect `SM8550` (`adb shell getprop ro.soc.model`) |
| Android / One UI version | `adb shell getprop ro.build.version.release` / `ro.build.version.oneui` |
| Free storage | |
| Build under test | git SHA + flavor |

## Cloud-only baseline (before any local engine lands)

| Metric | Value | How measured |
| --- | --- | --- |
| Cold start (launcher → first frame) | | `adb shell am start -W com.edgehybrid.agent/.MainActivity` |
| Idle PSS after 30 s | | `adb shell dumpsys meminfo com.edgehybrid.agent` |
| Cloud time-to-first-token (p50) | | in-app telemetry, 10 turns |
| Cloud full-turn latency (p50) | | in-app telemetry, 10 turns |
| Battery drop over 20 chat turns | | `adb shell dumpsys battery` before/after |
| Debug APK size | | `ls -la app/build/outputs/apk/debug/` |

## Local inference (fill during P1)

| Model | Backend | TTFT (512 tok prompt) | Prefill tok/s | Decode tok/s | Peak PSS | Notes |
| --- | --- | --- | --- | --- | --- | --- |
| Gemma 3 1B (int4) | NPU/GPU/CPU | | | | | initial target ≥ 10 tok/s decode |
| Gemma 4 E2B | GPU→CPU | | | | | initial target ≥ 8 tok/s decode, TTFT < 3 s |
| FunctionGemma 270M (Tier-0) | CPU | | | | | p50 < 400 ms per tool decision |
| EmbeddingGemma 2 270M (P5) | CPU | | | | | indexing throughput |

## Sustained load (P10.1)

| Metric | Target | Value |
| --- | --- | --- |
| 10 min continuous generation — decode retention | ≥ 60 % of initial | |
| Temperature / throttle notes | | |
| Battery: 100 local turns vs 100 cloud turns | record both | |

## Regression rule

CI cannot run these; they are recorded here per release. A phase ships only if it does
not regress the cloud baseline and its own local targets above.

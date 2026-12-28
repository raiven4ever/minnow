# Shared workspace verification against v0.6.0

The [reviewed source fingerprint](OWNERSHIP.md) is `a03fef5b0cdf5ba3b2ee8e18a0f303645834b8412fb7f2914701e0962ecbca19`. The frozen reference is `1ae3c2fbbbc0bef470440d1bd585c74e57aab9f6`. The measured production tree contains 13,537 lines, including 2,936 application and 1,110 SDK lines of Luau (29.89% combined). The release has 14,158 lines. Neither count is an acceptance gate.

## Compatibility

- Both Gradle builds passed sequentially. Seven verification tests and eight benchmark tests passed. Fast and full migration checks passed. Both packaged archives matched the workspace, including the shared entry point.
- All 95 release test identities passed. The 13-step Android trace matched. Eight Android images and four Windows images had 0.0000% changed pixels under the frozen comparison rules. Windows renders Home and Survival at two window sizes.
- The separate Android instrumentation run passed the database migration, membership, duplicate, expiry, selected launch, Survival filters and progression, last played, bot and Recall checks. The Survival check reads completion controls from the real packaged workspace and sends the Next position event. A separate emulator walkthrough opened the weakest combination and match preview, Fischer Random, Analysis tools and Library, then returned to Analysis and Home.
- Windows tests cover pairing, revocation, conflicting progress, reload state, recovery from an invalid edit and a temporary editor shortcut and unrated Black practice mode. See [the Luau walkthrough](../docs/LUAU.md).
- Coverage is limited to these fixtures and interactions. No production profiles were paired. The runs do not certify every animation, physical Android hardware or a newly signed installer.

## Performance

See [the measurement protocol](BENCHMARK.md). Values are means of paired launches. Interaction observations are per-launch p95. The last column is the 95% paired bootstrap interval for rewrite minus release. CPU differences are percentage points of one core. Smaller values are better. Each launch requested 20 actions of each kind and 15 seconds of idle sampling. The 1,000-game database was identical between versions within each comparison.

### Windows

Ten complete pairs used the final Windows launcher. Startup was previously 675 ms slower in the earlier combined run. Starting the Lute process alongside Compose initialization removed that measured regression in the repeat. The two runs have different release timings, so the exact benefit is uncertain.

| Metric | Release | Rewrite | Change | 95% interval |
|---|---:|---:|---:|---:|
| Startup, ms | 3312.521 | 3131.388 | -181.133 | -475.673 to +35.727 |
| Navigation p95, ms | 104.205 | 102.122 | -2.083 | -4.950 to -0.421 |
| Board p95, ms | 20.254 | 20.267 | +0.013 | -0.179 to +0.218 |
| Library, ms | 176.016 | 189.514 | +13.498 | +6.331 to +21.844 |
| Working set, MiB | 251.866 | 273.407 | +21.541 | +20.797 to +22.305 |
| Idle CPU, % | 0.260 | 0.167 | -0.094 | -0.198 to +0.021 |

Navigation improved. Library and memory regressed. Other differences are inconclusive. The Java process averaged 253.06 MiB against 251.87 MiB. Lute added 13.61 MiB and its console host added 6.74 MiB. The packaged Windows transport keeps this overhead for the lifetime of the workspace. Replacing the process would require validating an alternative deployment method on systems with native code signing restrictions.

Library now batches data for the visible range, starts with 16 rows and encodes decimal grid IDs together. The diagnostic counted seven synchronous calls at 1, 10, 100, 500 and 1,000 items, including zero individual description requests. The frame was 10,065 bytes at 1,000 items. The ordered ID list still scales with collection size. The remaining 13.5 ms includes database, transport and rendering time. These timings do not isolate their contributions.

Windows distribution JARs grew from 146,066,154 to 148,878,918 bytes (+1.93%). This excludes the common JVM and engine files.

### Android

Nine complete pairs ran on the API 37 x86_64 emulator. The probe could not find an enabled action during the sixth rewrite launch. All 20 launches confirmed the fixture digest before starting. The incomplete pair is retained in the raw data. All Android verdicts are inconclusive under the ten-pair rule, including intervals that exclude zero.

| Metric | Release | Rewrite | Change | 95% interval |
|---|---:|---:|---:|---:|
| Startup, ms | 1957.738 | 2043.206 | +85.468 | -22.808 to +190.692 |
| Navigation p95, ms | 341.463 | 333.112 | -8.351 | -64.791 to +38.527 |
| Board p95, ms | 153.184 | 163.323 | +10.139 | +4.567 to +15.699 |
| Library, ms | 309.711 | 342.429 | +32.717 | -6.148 to +74.939 |
| RSS, MiB | 176.449 | 178.898 | +2.448 | +1.497 to +3.226 |
| Idle CPU, % | 0.862 | 0.803 | -0.059 | -0.272 to +0.132 |

The higher board latency and memory readings warrant follow-up on a physical device. Play-only preparation skips the bookmark query and Library uses the same batched grid as Windows. Android uses the embedded interpreter. Windows child-process overhead cannot explain these observations. Release x86_64 APK size grew from 119,062,409 to 119,428,212 bytes (+0.31%).

## Local evidence

- `build/final-parity.log`, `build/device-audit.log`, `build/ranking-win.log` and `build/ranking.log` contain verification and build output.
- `build/runtime-benchmarks/tmpkdtqwuhe` contains the final default run for both platforms. See raw.json and summary.json for sample variance, per-launch measurements, process trees and package hashes. The console report is in `build/ranking-runtime.log`.
- Earlier runs are separate. Windows had visibility and accessibility issues. Two Android trials in an earlier run showed empty libraries. The runner now requires a matching fixture checksum before timing. No earlier sample was pooled into either table.

# Minnow story workflow

Use one agent by default. The same agent plans, implements, reviews, tests and integrates a related batch. Independent review is optional. Keep setup, planning and review requests within their stated limits.

## Start or resume

1. Read [AGENTS.md](../AGENTS.md), the relevant headings in the primary checkout's `docs/user-stories.md` and the applicable entries in `stories/PLAN.md` and `stories/US-XX/STATUS.md`. Preserve original IDs and criterion labels such as US-03.A. Never silently edit the story source. Recover the primary checkout if the source is missing.
2. Check `git status --short`, relevant diffs and the base revision. Preserve unrelated changes. Consult the relevant parts of [architecture](ARCHITECTURE.md), [design](DESIGN_SYSTEM.md), [research](references/README.md) and prior decisions. Reuse approved research, SVGs and contracts. Investigate only gaps or material changes.
3. On resume compare `Get-FileHash docs/user-stories.md` with the last recorded SHA-256. If it changed, compare affected story blocks and shared rules. Existing block hashes cover raw bytes from the story heading up to the next H2 or H3. Trace changes through dependencies, designs, approvals, specs, code and tests. Recheck missing baselines directly and resume at the earliest affected stage.
4. For a full backlog, check the complete inventory and dependency graph first. Reuse the current plan when valid. Group related work by shared contracts and ready dependencies. Story numbers identify stories and do not set priority.

## Deliver a batch

- Compare each criterion against the current app. Identify shared components, state ownership, migrations, error paths and tests before editing. Implement shared contracts once, then their consumers. Follow the repository's Java and Compose boundaries.
- The owner gives standing approval for routine implementation and verified handoffs within approved scope. Continue through authorized batches without waiting for an independent reviewer or another routine sign-off. Report the results together. Distinguish standing approval from explicit owner testing or feedback.
- Ask before resolving proposed, pending or ambiguous product requirements, materially changing behavior or approved UX, introducing a new interface, making major architectural changes or taking destructive actions. Present related design changes together with editable SVGs, interactions and the affected IDs. Hold only dependent work. Respect any explicit review checkpoint in the current request.
- Review the combined diff against the source criteria, approved visuals and existing behavior. Check failure paths and regressions. Fix defects at the source and repeat affected checks. Record this as self-review. Close only verified criteria. Carry forward missing evidence or blockers, including future integration checks.
- Keep local story material out of commits unless explicitly requested. Standing approval does not authorize publishing, pushing, discarding user work or changing the story source.

## Verification

Use the [build guide](../README.md#development) and [engine notes](engines.md). On Windows run the project wrapper from the repository root.

- During development run focused tests or `.\gradlew.bat check`. Targeted tasks include `:audit:test`, `testDebugUnitTest`, `lintDebug` and `staticAnalysis`. Run `.\gradlew.bat build` on the integrated batch. Keep all quality checks enabled. Run `dependencyFreshness` separately for dependency reviews.
- For runtime changes, run a shared device or emulator pass on the integrated build where available. Check `adb devices -l`, `emulator -list-avds` and native ABI compatibility. Use a safe target and preserve user installs and data. Exercise relevant flows, visual fidelity, accessibility, cancellation, Back, failures and restoration. Retest affected paths after fixes.
- Report actual commands, outcomes, relevant cache reuse, device details and untested paths. A passing build alone cannot establish UI behavior. Do not report checks that were never run as passed.

## Progress and recovery

Keep one short update per batch in `stories/PLAN.md`. Update affected STATUS records with criteria, implementation paths, evidence, remaining work, decisions and next action. Link shared reports once. Add separate STORY, IMPACT, RESEARCH, SPEC, design or TEST_REPORT files only when they add useful detail. Update shared guides when a lasting convention changes.

## Optional delegation

Only use additional agents when the owner explicitly requests them for the task. The profiles in [the agents directory](../.codex/agents/) remain available for that case. Invoke the requested profile by name. If the client only supports task names and messages, instruct the child to read and follow the corresponding TOML's `developer_instructions`. If unavailable, report the limitation and continue solo where authorized. Never label self-review independent.

For parallel work, give each worker the IDs, criteria, relevant inputs, ownership boundaries, contracts and expected checks. Use a single writer for each shared component, migration and status record. Prefer isolated worktrees when safe. Ignored and uncommitted inputs stay in the primary checkout. Serialize overlapping edits, builds and device use. Integrate in dependency order and verify the combined result.

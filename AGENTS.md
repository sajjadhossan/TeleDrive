# TeleDrive — Project Agent Rules

Lean, token-efficient workflow combining the installed skills (`lean-build`, `surgical-patch`, `safe-refactor`, `antislop`, `impeccable`, `caveman`, `Gravitas`, `verify-and-stop`, `context7`, `graphify`).

## 1. Understand Before Editing
- Read target files, callers, and `docs/ARCHITECTURE.md` before changing code.
- If `graphify-out/` exists, query the knowledge graph before scanning raw files.
- Use `context7` (`ctx7`) for Tauri 2, React 19, and Rust crate APIs instead of guessing.
- If requirements or branch target (`main` vs `feature/cloudnest-app-shell`) are ambiguous, ask first.

## 2. Minimal, Non-Duplicate Implementation (`lean-build` + `surgical-patch`)
- Implement **only** what was asked. No speculative abstractions, unused helpers, or extra files.
- Never duplicate logic: extract a shared helper or parameterize variants when two blocks repeat.
- Keep functions small, shallow, and single-purpose.
- Keep diffs strictly within the declared task scope.

## 3. Concise Text, Tags & Clean UI (`antislop` + `impeccable` + `caveman`)
- Shorten verbose labels, tags, UI copy, and docs—zero AI filler (`antislop-copywriting`, `antislop-code`).
- No generic AI-slop comments; comment only non-obvious *why*, never *what*.
- Follow `impeccable`, `antislop-ui`, `antislop-human`, and `antislop-layoutmobile` for clean, accessible, mobile-friendly UI.

## 4. Verification & Post-Task Explanation (`Gravitas` + `verify-and-stop`)
- Never claim checks passed unless actually run. (Note: this Android host has no `pnpm`/`cargo`; GitHub Actions runs `ci.yml` and `apk.yml` on push.)
- Never mark unverified Telegram/native features as `done`.
- After every change, explain clearly in the user's language: what changed, which files were touched, and what was verified vs. pending CI.

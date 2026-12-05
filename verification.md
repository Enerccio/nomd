# Verification log

A log of which model verified which commits. The rules are in `CLAUDE.md`, the reason is in `DESIGN.md` → Who wrote and
who verified the code. The scheme is the one of the sibling projects Joi and vtes.

**Unverified:** every commit up to `aba3c71` (the six commits from `e85d648` to `aba3c71`, written before this log
existed, with no row under Written by), so the first verification goes over the whole code. Any later commit with no row
under Written by is unverified too.

Also unverified (written by another model): child of `7da6f1d`, child of `870c5f5`, child of `ac2c39e`, child of `0e80b19`, child of `d46ef0e`.
Also unverified: child of `d234179` (the manual: its user and developer pages were written by `claude-sonnet-5-5` subagents).

**Verifier (top choice):** `claude-opus-5-5` at `medium` reasoning. Verify with it unless the user picks another. A
commit it writes is verified as it is written (auto-verified).

**Latest commit when the log started:** `aba3c71`

## Verifications

A row says a model reviewed the commits, not that they are correct. The notes say how: what was read, whether the
tests were run, what was fixed. **Reasoning** is the reasoning (effort) level the verifying model ran at, as its
environment reports it (`CLAUDE_EFFORT`); a lower level reads less carefully, so a later verification may want to redo
it. The commits the verifying model makes during a verification (fixes, docs, stamps) are part of its row and verified
with it, and the commits it checked come off the Unverified list. Do not rebase or squash verified history: the hashes
here would point at nothing.

| Date | Verified by | Reasoning | Commits | Notes |
|------|-------------|-----------|---------|-------|

## Written by

A row for every commit a model writes, **written in that commit by its author**. A commit cannot contain its own hash,
so the row names its **parent** (`git rev-parse HEAD` before committing): "the commit whose parent is `<Parent commit>`
was written by `<model>`". Everything in the row is known to the author as they commit; nothing is filled in later from
memory or guesswork. **Commit** is the commit's own hash, for people, added later by anyone when it is handy
(`git log --format='%h %p'` or `git blame` on the row give it); a blank one changes nothing. **Verified** says whether it
was auto-verified: written by the verifier at its reasoning level. One that wasn't goes on the Unverified list above (as
"child of `<parent>`") until a verification reviews it. **A commit with no row** (written by a person, a row forgotten)
is unverified, whatever wrote it.

| Parent commit | Commit | Written by | Verified |
|---------------|--------|------------|----------|
| `aba3c71` |  | `claude-opus-5-5` | yes (auto) |
| `9f26445` |  | `claude-opus-5-5` | yes (auto) |
| `92e1939` |  | `claude-opus-5-5` | yes (auto) |
| `b634784` |  | `claude-opus-5-5` | yes (auto) |
| `350d8f7` |  | `claude-opus-5-5` | yes (auto) |
| `0eea7b5` |  | `claude-opus-5-5` | yes (auto) |
| `dd226b5` |  | `claude-opus-5-5` | yes (auto) |
| `3449022` |  | `claude-opus-5-5` | yes (auto) |
| `608f643` |  | `claude-opus-5-5` | yes (auto) |
| `c1561ef` |  | `claude-opus-5-5` | yes (auto) |
| `bd9bbd0` |  | `claude-opus-5-5` | yes (auto) |
| `0feb99a` |  | `claude-opus-5-5` | yes (auto) |
| `8050b59` |  | `claude-opus-5-5` | yes (auto) |
| `7564c8f` |  | `claude-opus-5-5` | yes (auto) |
| `676debd` |  | `claude-opus-5-5` | yes (auto) |
| `f6d6aab` |  | `claude-opus-5-5` | yes (auto) |
| `44845f8` |  | `claude-opus-5-5` | yes (auto) |
| `79daf51` |  | `claude-opus-5-5` | yes (auto) |
| `3514fe4` |  | `claude-opus-5-5` | yes (auto) |
| `7349385` |  | `claude-opus-5-5` | yes (auto) |
| `c08e0c0` |  | `claude-opus-5-5` | yes (auto) |
| `840689b` |  | `claude-opus-5-5` | yes (auto) |
| `46c5057` |  | `claude-opus-5-5` | yes (auto) |
| `215b5cb` |  | `claude-opus-5-5` | yes (auto) |
| `70976e7` |  | `claude-opus-5-5` | yes (auto) |
| `1b3cb1f` |  | `claude-opus-5-5` | yes (auto) |
| `11af2eb` |  | `claude-opus-5-5` | yes (auto) |
| `2a544a0` |  | `claude-opus-5-5` | yes (auto) |
| `1b4baad` |  | `claude-opus-5-5` | yes (auto) |
| `495479e` |  | `claude-opus-5-5` | yes (auto) |
| `0d20dbf` |  | `claude-opus-5-5` | yes (auto) |
| `7f33b8d` |  | `claude-opus-5-5` | yes (auto) |
| `9d0662c` |  | `claude-opus-5-5` | yes (auto) |
| `44b8ffd` |  | `claude-opus-5-5` | yes (auto) |
| `d234179` |  | `claude-opus-5-5` (screenshots, setup); `claude-sonnet-5-5` (manual pages) | no |
| `eacebb7` |  | `claude-opus-5-5` | yes (auto) |
| `4c4f4ef` |  | `claude-opus-5-5` | yes (auto) |
| `8a8ae82` |  | `claude-opus-5-5` | yes (auto) |
| `5fe2a1c` |  | `claude-opus-5-5` | yes (auto) |
| `33da01a` |  | `claude-opus-5-5` | yes (auto) |
| `61ea3e6` |  | `claude-opus-5-5` | yes (auto) |
| `7da6f1d` |  | `claude-sonnet-5-5` | no |
| `870c5f5` |  | `claude-sonnet-5-5` | no |
| `ac2c39e` |  | `claude-sonnet-5-5` | no |
| `0e80b19` |  | `claude-sonnet-5-5` | no |
| `d46ef0e` |  | `claude-sonnet-5-5` | no |
| `e1aa5cb` |  | `claude-opus-5-5` | yes (auto) |
| `2d8cd98` |  | `claude-opus-5-5` | yes (auto) |

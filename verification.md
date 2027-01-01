# Verification log

A log of which model verified which commits. The rules are in `CLAUDE.md`, the reason is in `DESIGN.md` → Who wrote and
who verified the code. The scheme is the one of the sibling projects Joi and vtes.

**Unverified:** every commit up to `aba3c71` (the six commits from `e85d648` to `aba3c71`, written before this log
existed, with no row under Written by), so the first verification goes over the whole code. Any later commit with no row
under Written by is unverified too.

Also unverified: child of `d234179` (the manual: its user and developer pages were written by `claude-sonnet-5-5` subagents).

Also unverified: child of `68803c3`, child of `ca1a650`, child of `2cfd7b3`, child of `d4d4f77`, child of `06cb286`, child of `ea49a87`, child of `28ad467`, child of `bc9bc2c`, child of `418b6ab`, child of `9bd546a`, child of `fbd8db3`, child of `ceb108f`, child of `3016df3` (written at a reasoning level not certain to be `medium`)., child of `3ad4c2a`, child of `96e2a6a`, child of `3b1bf3e`, child of `e064e4c`, child of `3edb677`, child of `c7c83cc`

**Verifier (top choice):** `claude-opus-5-5` or its successor `claude-opus-5-6`, at `medium` reasoning. Verify with it unless the user picks another. A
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
| 2026-12-05 | `claude-opus-5-5` | `medium` | `870c5f5` `ac2c39e` `0e80b19` `d46ef0e` `e1aa5cb` (the children of `7da6f1d`, `870c5f5`, `ac2c39e`, `0e80b19`, `d46ef0e`) | Read each diff and the code around it (the webhook actor and its scope; the water of the day in the service, the API, the UI and the targets; the pasted pictures; the kept recipe-assistant conversation, its entity, migration, service and dialogs; the water bar with the food water and WaterAddDialog). Fixed: the water of a day read in a read-only transaction created the user's settings (`findOrBlank` now); `PUT /days/{day}` with `completed:false` and water was refused on a finished day (it reopens first and finishes last, tested); the WaterTargets javadoc still said the food's water is not counted; WaterAddDialog's step of 50 from a minimum of 1 marked amounts such as 330 ml invalid (no step now); a recipe that already had its own conversation left the unsaved one to come back with the next new recipe (deleted now). Noted, not changed: the API, webhooks and the iPhone show the logged water only (DESIGN says so). Full suite run: 373 tests pass. The manual (child of `d234179`) is not part of this verification. |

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
| `2e76917` |  | `claude-opus-5-5` | yes (auto) |
| `93e400e` |  | `claude-opus-5-5` | yes (auto) |
| `7e1f023` |  | `claude-opus-5-5` | yes (auto) |
| `8d2eaba` |  | `claude-opus-5-5` | yes (auto) |
| `dc7ce2a` |  | `claude-opus-5-5` | yes (auto) |
| `040a972` |  | `claude-opus-5-5` | yes (auto) |
| `46c96a3` |  | `claude-opus-5-5` | yes (auto) |
| `5f75e92` |  | `claude-opus-5-5` | yes (auto) |
| `92f1e87` |  | `claude-opus-5-5` | yes (auto) |
| `6d04059` |  | `claude-opus-5-5` | yes (auto) |
| `c1868cf` |  | `claude-opus-5-5` | yes (auto) |
| `f85c1a8` |  | `claude-opus-5-5` | yes (auto) |
| `37578b2` |  | `claude-opus-5-5` | yes (auto) |
| `f441a55` |  | `claude-opus-5-5` | yes (auto) |
| `54c6c96` |  | `claude-opus-5-5` | yes (auto) |
| `c142f7f` |  | `claude-opus-5-5` | yes (auto) |
| `15dca89` |  | `claude-opus-5-5` | yes (auto) |
| `acf20cc` |  | `claude-opus-5-5` | yes (auto) |
| `48cd8d9` |  | `claude-opus-5-5` | yes (auto) |
| `e18dae0` |  | `claude-opus-5-5` | yes (auto) |
| `20c4552` |  | `claude-opus-5-5` | yes (auto) |
| `61d8396` |  | `claude-opus-5-5` | yes (auto) |
| `65fc22a` |  | `claude-opus-5-5` | yes (auto) |
| `1d014cf` |  | `claude-opus-5-5` | yes (auto) |
| `dcd5b68` |  | `claude-opus-5-5` | yes (auto) |
| `b9c139c` |  | `claude-opus-5-5` | yes (auto) |
| `5dd1cac` |  | `claude-opus-5-5` | yes (auto) |
| `64b926f` |  | `claude-opus-5-5` | yes (auto) |
| `dfefbf5` |  | `claude-opus-5-5` | yes (auto) |
| `5cccc02` |  | `claude-opus-5-5` | yes (auto) |
| `646eb68` |  | `claude-opus-5-5` | yes (auto) |
| `ac5b218` |  | `claude-opus-5-5` | yes (auto) |
| `68e957d` |  | `claude-opus-5-5` | yes (auto) |
| `34ae58f` |  | `claude-opus-5-5` | yes (auto) |
| `0edf4ac` |  | `claude-opus-5-5` | yes (auto) |
| `e17ee15` |  | `claude-opus-5-5` | yes (auto) |
| `63bb08a` |  | `claude-opus-5-5` | yes (auto) |
| `b246cf5` |  | `claude-opus-5-5` | yes (auto) |
| `5a02fad` |  | `claude-opus-5-5` | yes (auto) |
| `229491b` |  | `claude-opus-5-5` | yes (auto) |
| `05efaf1` |  | `claude-opus-5-5` | yes (auto) |
| `67a5de4` |  | `claude-opus-5-5` | yes (auto) |
| `8ad692e` |  | `claude-opus-5-5` | yes (auto) |
| `fd12ec7` |  | `claude-opus-5-5` | yes (auto) |
| `0d37514` |  | `claude-opus-5-5` | yes (auto) |
| `41cc1f9` |  | `claude-opus-5-5` | yes (auto) |
| `a999f5c` |  | `claude-opus-5-5` | yes (auto) |
| `7536329` |  | `claude-opus-5-5` | yes (auto) |
| `16198f0` |  | `claude-opus-5-5` | yes (auto) |
| `7563500` |  | `claude-opus-5-5` | yes (auto) |
| `0553ea3` |  | `claude-opus-5-5` | yes (auto) |
| `3195c68` |  | `claude-opus-5-5` | yes (auto) |
| `3a5f633` |  | `claude-opus-5-5` | yes (auto) |
| `423bbf2` |  | `claude-opus-5-5` | yes (auto) |
| `5232f34` |  | `claude-opus-5-5` | yes (auto) |
| `ca172ef` |  | `claude-opus-5-5` | yes (auto) |
| `6ec3481` |  | `claude-opus-5-5` | yes (auto) |
| `63bbba5` |  | `claude-opus-5-5` | yes (auto) |
| `81c4023` |  | `claude-opus-5-5` | yes (auto) |
| `07860d9` |  | `claude-opus-5-5` | yes (auto) |
| `f0a74cd` |  | `claude-opus-5-5` | yes (auto) |
| `9f32526` |  | `claude-opus-5-5` | yes (auto) |
| `b867c8a` |  | `claude-opus-5-5` | yes (auto) |
| `cf26198` |  | `claude-opus-5-5` | yes (auto) |
| `ab572dc` |  | `claude-opus-5-5` | yes (auto) |
| `d321179` |  | `claude-opus-5-5` | yes (auto) |
| `8353f7f` |  | `claude-opus-5-5` | yes (auto) |
| `cdba9f3` |  | `claude-opus-5-5` | yes (auto) |
| `9538d77` |  | `claude-opus-5-5` | yes (auto) |
| `eec7090` |  | `claude-opus-5-5` | yes (auto) |
| `6d249f9` |  | `claude-opus-5-5` | yes (auto) |
| `a1701a4` |  | `claude-opus-5-5` | yes (auto) |
| `60e720c` |  | `claude-opus-5-5` | yes (auto) |
| `6e79338` |  | `claude-opus-5-5` | yes (auto) |
| `09c7efc` |  | `claude-opus-5-5` | yes (auto) |
| `a9c8126` |  | `claude-opus-5-5` | yes (auto) |
| `173167b` |  | `claude-opus-5-5` | yes (auto) |
| `31c5bf9` |  | `claude-opus-5-5` | yes (auto) |
| `3542e75` |  | `claude-opus-5-5` | yes (auto) |
| `9de0e32` |  | `claude-opus-5-5` | yes (auto) |
| `640cbd9` |  | `claude-opus-5-5` | yes (auto) |
| `46612d8` |  | `claude-opus-5-5` | yes (auto) |
| `13a28b6` |  | `claude-opus-5-5` | yes (auto) |
| `d67afbc` |  | `claude-opus-5-5` | yes (auto) |
| `a6d13fd` |  | `claude-opus-5-5` | yes (auto) |
| `856cf85` |  | `claude-opus-5-5` | yes (auto) |
| `7e20cfc` |  | `claude-opus-5-5` | yes (auto) |
| `939f6b6` |  | `claude-opus-5-5` | yes (auto) |
| `82e0b73` |  | `claude-opus-5-5` | yes (auto) |
| `0258038` |  | `claude-opus-5-5` | yes (auto) |
| `fa9f3b2` |  | `claude-opus-5-5` | yes (auto) |
| `761c82d` |  | `claude-opus-5-5` | yes (auto) |
| `ef9dad1` |  | `claude-opus-5-5` | yes (auto) |
| `589daa7` |  | `claude-opus-5-5` | yes (auto) |
| `92c9f9e` |  | `claude-opus-5-5` | yes (auto) |
| `a9b77d8` |  | `claude-opus-5-5` | yes (auto) |
| `9395037` |  | `claude-opus-5-5` | yes (auto) |
| `1d1f675` |  | `claude-opus-5-5` | yes (auto) |
| `b498cd4` |  | `claude-opus-5-5` | yes (auto) |
| `d48d375` |  | `claude-opus-5-5` | yes (auto) |
| `c43efc0` |  | `claude-opus-5-5` | yes (auto) |
| `b80d849` |  | `claude-opus-5-5` | yes (auto) |
| `483a192` |  | `claude-opus-5-5` | yes (auto) |
| `5f9503c` |  | `claude-opus-5-5` | yes (auto) |
| `b80c678` |  | `claude-opus-5-6` | yes (auto) |
| `9c15d10` |  | `claude-opus-5-6` | yes (auto) |
| `8da6afa` |  | `claude-opus-5-6` | yes (auto) |
| `209a876` |  | `claude-opus-5-6` | yes (auto) |
| `ba7f25f` |  | `claude-opus-5-6` | yes (auto) |
| `7d97d35` |  | `claude-opus-5-6` | yes (auto) |
| `e29d856` |  | `claude-opus-5-6` | yes (auto) |
| `1da51d4` |  | `claude-opus-5-6` | yes (auto) |
| `ca2f69f` |  | `claude-opus-5-6` | yes (auto) |
| `7d9e7b0` |  | `claude-opus-5-6` | yes (auto) |
| `8745f2e` |  | `claude-opus-5-6` | yes (auto) |
| `520eb09` |  | `claude-opus-5-6` | yes (auto) |
| `84a319d` |  | `claude-opus-5-6` | yes (auto) |
| `b926a5a` |  | `claude-opus-5-6` | yes (auto) |
| `937e00e` |  | `claude-opus-5-6` | yes (auto) |
| `e41b740` |  | `claude-opus-5-6` | yes (auto) |
| `d340b07` |  | `claude-opus-5-6` | yes (auto) |
| `26e1691` |  | `claude-opus-5-6` | yes (auto) |
| `e6e0090` |  | `claude-opus-5-6` | yes (auto) |
| `727abae` |  | `claude-opus-5-6` | yes (auto) |
| `3da11a7` |  | `claude-opus-5-6` | yes (auto) |
| `583b68a` |  | `claude-opus-5-6` | yes (auto) |
| `2eab558` |  | `claude-opus-5-6` | yes (auto) |
| `be2b332` |  | `claude-opus-5-6` | yes (auto) |
| `68803c3` |  | `claude-opus-5-6` | no |
| `ca1a650` |  | `claude-opus-5-6` | no |
| `2cfd7b3` |  | `claude-opus-5-6` | no |
| `d4d4f77` |  | `claude-opus-5-6` | no |
| `06cb286` |  | `claude-opus-5-6` | no |
| `ea49a87` |  | `claude-opus-5-6` | no |
| `28ad467` |  | `claude-opus-5-6` | no |
| `bc9bc2c` |  | `claude-opus-5-6` | no |
| `418b6ab` |  | `claude-opus-5-6` | no |
| `9bd546a` |  | `claude-opus-5-6` | no |
| `fbd8db3` |  | `claude-opus-5-6` | no |
| `ceb108f` |  | `claude-opus-5-6` | no |
| `3016df3` |  | `claude-opus-5-6` | no |
| `7fc74ec` |  | `claude-opus-5-6` | yes (auto) |
| `228b92b` |  | `claude-opus-5-6` | yes (auto) |
| `a3944d2` |  | `claude-opus-5-6` | yes (auto) |
| `6584b6c` |  | `claude-opus-5-6` | yes (auto) |
| `a309c68` |  | `claude-opus-5-6` | yes (auto) |
| `5a4ee2c` |  | `claude-opus-5-6` | yes (auto) |
| `0aa4d14` |  | `claude-opus-5-6` | yes (auto) |
| `387f0f9` |  | `claude-opus-5-6` | yes (auto) |
| `fb3bc86` |  | `claude-opus-5-6` | yes (auto) |
| `a8feb50` |  | `claude-opus-5-6` | yes (auto) |
| `6228575` |  | `claude-opus-5-6` | yes (auto) |
| `4ef7317` |  | `claude-opus-5-6` | yes (auto) |
| `ec127a9` |  | `claude-opus-5-6` | yes (auto) |
| `403d100` |  | `claude-opus-5-6` | yes (auto) |
| `c3aab56` |  | `claude-opus-5-6` | yes (auto) |
| `f084f3f` |  | `claude-opus-5-6` | yes (auto) |
| `d302883` |  | `claude-opus-5-6` | yes (auto) |
| `410491e` |  | `claude-opus-5-6` | yes (auto) |
| `9f0890c` |  | `claude-opus-5-6` | yes (auto) |
| `ac7a6b9` |  | `claude-opus-5-6` | yes (auto) |
| `3ad4c2a` |  | `claude-fable-5-2` | no |
| `96e2a6a` |  | `claude-fable-5-2` | no |
| `3b1bf3e` |  | `claude-fable-5-2` | no |
| `e064e4c` |  | `claude-fable-5-2` | no |
| `3edb677` |  | `claude-fable-5-2` | no |
| `c7c83cc` |  | `claude-fable-5-2` | no |
| `b1deec7` |  | `claude-opus-5-6` | yes (auto) |
| `1cd4408` |  | `claude-opus-5-6` | yes (auto) |
| `a649755` |  | `claude-opus-5-6` | yes (auto) |
| `f1dcb9b` |  | `claude-opus-5-6` | yes (auto) |
| `f0a42b7` |  | `claude-opus-5-6` | yes (auto) |
| `91646ab` |  | `claude-opus-5-6` | yes (auto) |
| `d6f793b` |  | `claude-opus-5-6` | yes (auto) |
| `b8ca962` |  | `claude-opus-5-6` | yes (auto) |
| `ba2b2fd` |  | `claude-opus-5-6` | yes (auto) |

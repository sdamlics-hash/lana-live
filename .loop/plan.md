# LANA batch B1 — Project Memory v2 (2026-10-25)
Based on published stable LANA 1043; no server/VM/trading/credentials changed.
Build ONE integrated memory batch, no APK for isolated one-line fixes:
1. Structured, project-scoped explicit facts with ISO-UTC timestamps and source=user_explicit; private factual notes remain distinct from 8-turn chat history and ChatGPT history.
2. AndroidKeyStore AES-GCM encrypted atomic on-device storage in noBackup dir, bounded record counts, failure and tamper detected, no false success.
3. Voice **and typed** explicit commands: save for project, read project facts, list projects, search in project; never send the user's memory operations to the model. No automatic capture from ordinary chat.
4. User-initiated backup/restore (separate project facts only) with schema validation, confirmation and no silent overwrite; retain existing tasks/notes and backups.
5. CI regression tests (routing/false positives, project isolation, duplicate save, UTC timestamps, write failures, size rejection and restores), Android emulator persistence with screenshot. Never consider success based on a green compile alone.
6. Truthful UI: clearly state independent encrypted local project memory; Claude/Manus/ChatGPT history remain unconnected.

Tests: Kotlin JVM + Android emulator persisted-record verification; no SECRET in artifact, no external model calls. For physical acceptance: Samsung 1043 remains until an integrated candidate is verified; 10 voice commands and reboot/persistence plus backup/restore, without uninstall. Do not merge/publish with red CI. No production service changes. After five failed repair loops or same cause repeated, stop and revisit architecture.
Rollback: tag lana-stable-1043 unchanged, same signing identity and package; keep backup before dangerous restoration; reinstall/downgrade forbidden as potential data loss.


## B2 — LANA 1048 portrait clarity + voice acceptance (2026-11-22)
Baseline: signed LANA 1047 published 2026-11-21, SHA 745518f9; never overwrite/delete installed 1047 or signing material. Isolated branch: work/lana-1048-clear-portrait-20261122.
Reproduced flaw: shipped drawable android_team/assets/lana_approved_1047.jpg is 144x144 pixels (3,122 bytes); BitmapFactory scales it into a much larger Canvas. User observed blur.
Source recovery: user's own Library file "Futuristiska LANA AI portreta animācijā.gif" includes the approved art with six frames, each 506x508. First frame matches approved LANA AI robot portrait; a static 506x508 candidate has been extracted locally.
Acceptance: replace 144px drawable with a >=500px version of the SAME approved portrait, no new identity; verify source dimensions, resource wiring, Android unit tests/build, package/signing/version metadata and release asset hash. Do not call a build a device pass. Independent Samsung acceptance: 20 minutes of real speech, ten or more consecutive turns, STOP interrupts reliably, no duplicate turns, memory checkbox selection survives screen reopen and process restart.
Blockers: high-resolution binary not yet committed to GitHub, so NO 1048 APK or physical voice claim. No changes to server, GOLD/KRAKEN, secrets, or REAL. Rollback: keep signed release 1047 intact; new build only after checks pass and certificate matches prior signed package.


# LANA 1097 visual refresh

Baseline 0292c29 on 1095. Its team screen renders placeholder faces and its transport sparks circle Lana instead of following the roads. Bundle the four new portraits, retain truthful provider statuses, and draw decorative gold stars in both directions along the three roads. Capture narrow and wide layouts. Verify the signed candidate and an in-place rollback to the baseline through the existing Android workflow. Server and dialogue repairs remain outside this visual change.

## 1099 tablet layout

Use signed 1097 (c80b135) as the baseline. Remove the redundant header and slogan; retain a compact update control. Give the team panel extra height and width, enlarge Lana, and mark the costume with “AI Lana”. Keep the three approved assistant images and the dialogue controls. Verify the signed upgrade from 1097 and capture narrow and wide layouts. Rollback 1100 restores the 1097 build.

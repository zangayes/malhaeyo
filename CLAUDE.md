# 말해요 (Malhaeyo) – Android app for learning Korean

Gift app for a beginner (A1–A2) on an exchange semester in Korea: practical spoken Korean, English UI.
Built on SagsApp's patterns (`../SagsApp`). Kotlin + Jetpack Compose, single module (`app/`), package `com.malhaeyo.korean`.

## Privacy rule (hard)

The repo and releases are public. **Never write the learner's real name or nickname into any file, commit, release
note or artifact.** Her nickname is typed into the app's first-run setup screen and lives only in SharedPreferences
on her phone. Love messages in `notify/Love.kt` stay generic and use `{name}`.

## Content model

- Topics (categories) and items are created **on the phone** (AI or manually) and stored in `files/deck.json`
  (`data/DeckIO`), with a `.bak` copy, Android auto-backup and Export/Import in Settings. Updates must never wipe it.
- `assets/starter.json` = starter topics, added once on first start. Ids are fixed (`s-…`); never reuse ids –
  progress (`Store.srs`) and stars are stored per id.
- `assets/starter.json` currently: Greetings & basics, Numbers 1–10, At the café, Getting around, Family (78 items).
  An existing install never gets new starter topics (`Store.starterAdded`) – she can ask the AI instead.
- AI topic generation: `ai/Tutor.kt` (Azure OpenAI `gpt-4.1-mini` via `AzureOpenAiBackend`), strict JSON, validated.
- AI answer check (`Tutor.check`): runs automatically when an answer isn't an exact match. Lenient on purpose –
  "would a Korean understand her?" decides whether it counts; it also shows the natural way to say it.

## Code map

- `data/` – `Deck`/`Item`/`Category` + `DeckIO`, `Store` (observable SharedPreferences: settings, streak, SRS, stars)
- `logic/` – `Matcher` (Korean: spacing ignored, 요 politeness = close, jamo typos; English: lenient; unit-tested),
  `SessionBuilder` (modes, directions, distractors), `Speaker` + `AzureVoice` (female ko-KR neural voices, phone fallback)
- `notify/` – `Love` (message pools), `Reminder` (daily, surprise, milestones), `Stars` (2 h → 1 d → 3 d → 1 w → 2 w)
- `update/Updater` – app releases from GitHub (`malhaeyo.repo` in gradle.properties)
- `ui/` – Compose screens, paper/notebook style (serif headings, hairlines, line icons, no emoji in UI chrome),
  rose-tinted palette in `Theme.kt`. Hangul uses the sans `Korean*` text styles.

## Build & test

- `./gradlew assembleDebug testDebugUnitTest` (JDK 17, SDK 34). Windows sometimes locks dex files: retry.
- Emulator AVD `padelnotify`; its WireGuard VPN blocks app internet (start with `-dns-server 8.8.8.8`, ask the user).
- Repo: github.com/zangayes/malhaeyo (public). Release: `bash tools/release.sh "what changed"` – bumps versionCode,
  builds the signed APK, tests, commits, tags `v<code>`, pushes and creates the GitHub release. Only after the user says publish.
- Signing key `app/malhaeyo-release.jks` + passwords in `local.properties` are local only (git-ignored). Without them
  no update can be installed over her app – never lose or commit them.

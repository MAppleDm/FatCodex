# Changelog

User-facing releases follow `vMAJOR.MINOR.PATCH`. See [RELEASING.md](RELEASING.md).

## v0.8.0 — 2026-12-26

- Text and photo requests keep running after you leave the diary or swipe it away. Tap the progress notification to reopen FatCodex. Notification permission is optional.
- DeepSeek gets up to three attempts per request when a connection fails, an answer is malformed or nothing is recognized. The diary shows the current retry. Completed tool actions are preserved.
- Android version code is now 9. The APK can update v0.7.0 in place.

## v0.7.0 — 2026-12-20

- The diary groups foods from one message into a meal. See calories, protein, fat and carbs for the whole meal and for each portion. A dash marks any macro that cannot be calculated from the available data.
- Editing a portion or an ingredient updates the meal preview immediately. Recording waits for the edit to be saved.
- Tap the daily total and open **Day’s conversation** to review messages, answered questions and food database changes. Open questions and failed messages stay in the diary.
- Android version code is now 8. The APK can update v0.6.0 in place.

## v0.6.0 — 2026-11-28

- Tap the date in the diary to open the history calendar and export. History moved out of Settings.
- Settings groups diary tools, model controls, appearance, sound, and security. About shows the version, updates, and links, with expandable details about diary data.
- The chat has clearer cards for clarifications, food options, and confirmation before recording. Long messages can be read in full.
- The app's voice input and microphone permission were removed. Entries can be added by text or photo.
- Android version code is now 7. The APK can update v0.5.0 in place.

## v0.5.0 — 2026-10-29

- The chat reads like a messenger: your messages and picks on the right, the agent's replies, questions and changes on the left, in the order they happened. Answered questions stay in the chat instead of folding into the food.
- Questions, offers of values and changes to the food base are asked inside the chat where they came up; several offers (a receipt) can be answered one by one. "Записать?" above the input is one line.
- Swipe a food to the right to delete it, with a few seconds to bring it back.
- The agent thinks before it acts (DeepSeek thinking mode) and sees the day's earlier messages and each entry's food and numbers, so follow-ups such as "the same for the pasta" or "that chicken has more calories" work.
- A correction that names another food of the base now takes that food's numbers; new values offered for a recorded food make it wait for the pick; a dish whose ingredients do not add up to its calories is sent back to the agent instead of being offered.
- Android version code increases from 5 to 6; the package and signing identity remain compatible with v0.4.0.

## v0.4.0 — 2026-10-22

- Three appearance themes: Paper (warm light), Coal (charcoal dark), and Matcha (pistachio and cream).
- A theme picker in Settings with a saved choice and an option to follow the phone's light or dark appearance.
- A clearer diary header with larger calorie totals, quieter goals and macros, and a rounded input surface.
- Improved contrast, matching system bar icons, and a responsive summary for small screens and larger text.
- Android version code increases from 4 to 5; the package and signing identity remain compatible with v0.3.1.

## v0.3.1 — 2026-10-21

- Updated green-apple launcher icon with the shared SpendCodex and VibeNotes app-family styling, including adaptive and monochrome variants.
- Rebuilt the current food diary as an installable APK with an increased Android version code and the existing signing identity.

## v0.3.0 — 2026-10-18

- In-app checks for GitHub releases and APK downloads.
- Dishes with editable ingredients and matching calorie and macro totals.
- Health Connect integration for sleep, steps, workouts, and weight from connected devices.
- App lock using the system fingerprint, face, or device-credential prompt.
- Inter and custom fonts, optional food-entry sound, and animated daily totals.
- Photos from the gallery, including receipts and menus.
- Updated diary history, exports, and database migrations for the new data.

## v0.2.0 — 2026-10-06

- Local mode with a user-supplied DeepSeek key and a food database built from confirmed proposals.
- Food logging through text and photos, with explicit retry when the agent cannot process a message.
- Daily energy estimates from the initial questionnaire, with an adjustable correction.
- Photo thumbnails and diary export in Markdown, JSON, and CSV.
- In-app checks for GitHub releases and APK downloads.

Development build; device verification remains limited. See the [release notes](https://github.com/MAppleDm/FatCodex/releases/tag/v0.2.0) for the distributed APK and signing details.

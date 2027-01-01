# FR5.1 AI photo check: 60-photo test

- Test date: 2026-12-27
- Model: gemini-3.5-flash-lite
- Device: Pixel 9 emulator
- Method: instrumented test with the same model and prompt as the app; photos decoded and face-blurred before being sent
- Photos: 60 (20 flood, 20 fallen tree, 20 blocked drain)

| Category | Correct |
|---|---|
| Flood | 20/20 |
| Fallen tree | 20/20 |
| Blocked drain | 20/20 |
| **Total** | **60/60 (100%)** |

## Notes
- First run: 58/58 answered photos were correct; 2 photos timed out after 10 s (`blocked_drain_20.jpg`, `fallen_tree_01.webp`). Both were correct on retest. Counting timeouts as failures, the first run scored 58/60 (96.7%).

## Limitations
- Small test set with three known categories only; no unrelated or "unsure" photos.
- A 100% result on this set does not guarantee the same accuracy in real use.
- The test calls the model directly, not through the app's UI.

## FR5.1 AI Justification
- **Why AI over a simple alternative:** Flooded paths, fallen trees, and blocked drains vary widely in lighting, angle, and background, so simple rule-based heuristics (such as colour or texture thresholds) cannot reliably distinguish them. Vision AI suggests a category directly from the first face-blurred photo, speeding up incident reporting in heavy rain.
- **What happens when it is wrong or times out:** The AI suggestion is advisory only and opt-in. Reporters can change the suggested category or switch the AI check off and pick a category manually. If the request fails or hits the 10 s timeout, the app falls back cleanly to manual selection without blocking submission, and reports still require 3 confirmations (or staff confirmation) before turning a zone red.

## Test Dataset Sourcing & Storage Summary
- **Total Photos:** 60 (20 per category, numbered `01`–`20`)
- **Storage Path:** `app/src/androidTest/assets/test_photos/` (local only, not committed to Git per `ai-tests/README.md`)
- **Related Test Doc:** `ai-tests/photo-check-60-photo-test.md`
- **Collection Method:** Manually curated via Google Images public web search by hazard/scenario category
- **Intended Use & Compliance:** Internal academic evaluation only for the RainReady AI photo-check module (run via a local instrumented test, `AiAccuracyTest.kt`; the empty stub was removed from the repo in PR #55). Not redistributed or used for commercial purposes.
- **Provenance Limitation:** Individual source URLs were not logged at download time; category-level counts and file formats are documented below. For future releases or production deployment, replace web-sourced assets with self-captured photos or verified open-license datasets (e.g., CC0 / Wikimedia Commons).

### Category & Format Breakdown

| Category | Count | Formats | Naming Pattern | Storage Location |
|---|---:|---|---|---|
| Blocked Drain | 20 | `.jpg` (11), `.webp` (8), `.jpeg` (1) | `blocked_drain_01` – `blocked_drain_20` | `app/src/androidTest/assets/test_photos/` (local only) |
| Fallen Tree | 20 | `.webp` (15), `.jpg` (5) | `fallen_tree_01` – `fallen_tree_20` | `app/src/androidTest/assets/test_photos/` (local only) |
| Flood | 20 | `.jpg` (11), `.webp` (6), `.jpeg` (3) | `flood_01` – `flood_20` | `app/src/androidTest/assets/test_photos/` (local only) |
| **Total** | **60** | `.jpg` (27), `.webp` (29), `.jpeg` (4) | — | `app/src/androidTest/assets/test_photos/` (local only) |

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
- First run: 58/58 answered photos were correct; 2 photos timed out after 10 s
  (blocked_drain_20.jpg, fallen_tree_01.webp). Both were correct on retest.
  Counting timeouts as failures, the first run scored 58/60 (96.7%).

## Limitations
- Small test set with three known categories only; no unrelated or "unsure" photos.
- A 100% result on this set does not guarantee the same accuracy in real use.
- The test calls the model directly, not through the app's UI.

## FR5.1 AI Justification
- **Why AI over a simple alternative:** Flooded paths, fallen trees, and blocked drains vary widely in lighting, angle, and background, so simple rule-based heuristics (such as colour or texture thresholds) cannot reliably distinguish them. Vision AI suggests a category directly from the first face-blurred photo, speeding up incident reporting in heavy rain.
- **What happens when it is wrong or times out:** The AI suggestion is advisory only and opt-in. Reporters can change the suggested category or switch the AI check off and pick a category manually. If the request fails or hits the 10 s timeout, the app falls back cleanly to manual selection without blocking submission, and reports still require 3 confirmations (or staff confirmation) before turning a zone red.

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
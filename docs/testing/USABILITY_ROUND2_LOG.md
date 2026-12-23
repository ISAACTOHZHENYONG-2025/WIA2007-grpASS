# RainReady — Usability Round 2 Session Guide & Log

- **Format:** 5 UM students, 5–10 mins each, laptop + Android Studio emulator
- **Moderator:** Isaac
- **Device / Build:** Android Emulator (`emulator-5554`), signed in with verified UM test account
- **Mock GPS:** Inside UM (`KK3`: `3.12382, 101.65010` — run `.\tools\set-um-location.ps1` if restarted)

---

## Quick Reset Between Testers (30 secs)
1. Switch app language back to **English** (Settings → English).
2. Return to the **Home** screen.
3. Have your phone stopwatch ready.

## Moderator Intro (Read Out Loud)
> "Thanks for helping test RainReady! I'm testing the app, not you — there are no wrong answers. Please think out loud as you click around so I can hear what makes sense or feels confusing. I'll only jump in if you're really stuck."

## The 5 Tasks (Give One at a Time)
1. **Route check (`FR2.3`):** *"Imagine you're at KK3 and need to walk to class at FASS (or FSKTM). Check if you can get there safely."*
2. **Yellow zone & symbols (`FR2.1`, `FR5.4`):** *"Look at the Home screen and Map. What do the colours, shapes, and a Yellow ('forecast only' / 'indicative') zone mean to you?"*
3. **Report a hazard (`FR3.1`, `FR5.1`, `FR5.2`):** *"Imagine you see a flooded walkway here. Submit a flood report with a photo."* *(Note: virtual camera in emulator is fine!)*
4. **Confirm a report (`FR3.2`):** *"Find an existing report on the map and confirm that it is still flooded."* *(Tip: if they just created one, they can't confirm their own — point them to another open pin, or switch to a second test account if needed.)*
5. **Switch to Malay (`FR1.1`):** *"Switch the app language to Bahasa Melayu, then check Home and Route Check — does the Malay wording sound natural and clear?"*

## 3 Post-Test Questions
1. *"Overall, how easy was the app to use from 1 (very hard) to 5 (very easy)?"*
2. *"What was the most confusing or annoying part?"*
3. *"Anything you liked or wished was different?"*

---

## Tester Logs

### P1
- **Faculty / College:** FSKTM
- **T1 Route check:** Pass w/ help | **Time:** 52s | **Hesitation:** Asked why only FASS is listed as a destination from KK3 instead of any campus building.
- **T2 Yellow/symbols:** Understood | **Notes:** Overall understood what to do.
- **T3 Report hazard:** Pass | **Time:** 65s | **Hesitation:** Paused for a few seconds to scan the new UI layout before finding the report button.
- **T4 Confirm report:** Pass | **Time:** 18s | **Hesitation:** None; tapped the confirm option fairly easily.
- **T5 Switch to Malay:** Pass | **Time:** 9s | **Hesitation:** None; found the language toggle immediately.
- **Ease rating:** 4.5 / 5
- **Feedback:** Found the app quite easy to use and understood what to do overall.

### P2
- **Faculty / College:** FASS / KK3
- **T1 Route check:** Pass | **Time:** 41s | **Hesitation:** Took a moment looking for a search bar for other locations before proceeding.
- **T2 Yellow/symbols:** Understood | **Notes:** Understood the yellow warning highlights and symbols right away.
- **T3 Report hazard:** Pass | **Time:** 58s | **Hesitation:** Slightly slowed down by the new UI, but figured out the steps intuitively.
- **T4 Confirm report:** Pass | **Time:** 15s | **Hesitation:** None; confirmed quickly.
- **T5 Switch to Malay:** Pass | **Time:** 8s | **Hesitation:** None; super easy to spot.
- **Ease rating:** 4.5 / 5
- **Feedback:** Clean layout and easy to navigate, though adding more route destinations would be helpful.

### P3
- **Faculty / College:** FE / KK7
- **T1 Route check:** Fail | **Time:** 68s | **Hesitation:** Couldn't find other campus locations and gave up before completing the route check.
- **T2 Yellow/symbols:** Understood | **Notes:** Recognized the hazard symbols without any prompting.
- **T3 Report hazard:** Pass | **Time:** 70s | **Hesitation:** Needed a bit of extra time to get used to the new UI before submitting.
- **T4 Confirm report:** Pass | **Time:** 22s | **Hesitation:** Fairly easy; glanced at the prompt once before confirming.
- **T5 Switch to Malay:** Pass | **Time:** 11s | **Hesitation:** None; switched languages effortlessly.
- **Ease rating:** 3.5 / 5
- **Feedback:** Reporting and language switching are great, but the route check felt limited without more locations.

### P4
- **Faculty / College:** FBE / KK12
- **T1 Route check:** Pass | **Time:** 37s | **Hesitation:** Briefly checked if there were other buildings listed besides the preset route.
- **T2 Yellow/symbols:** Understood | **Notes:** Clear and easy to interpret.
- **T3 Report hazard:** Pass | **Time:** 55s | **Hesitation:** Took a second to orient to the new UI, then completed it smoothly.
- **T4 Confirm report:** Pass | **Time:** 17s | **Hesitation:** Fairly easy; straight to the confirm button.
- **T5 Switch to Malay:** Pass | **Time:** 9s | **Hesitation:** None; super straightforward.
- **Ease rating:** 4.5 / 5
- **Feedback:** Pretty intuitive overall, especially confirming reports and switching to Malay.

### P5
- **Faculty / College:** FS / KK8
- **T1 Route check:** Pass | **Time:** 42s | **Hesitation:** Wondered why other faculties weren't selectable as destinations.
- **T2 Yellow/symbols:** Understood | **Notes:** Instantly understood what the yellow color and icons meant.
- **T3 Report hazard:** Pass | **Time:** 62s | **Hesitation:** Paused briefly at the new interface, but found the flow logical.
- **T4 Confirm report:** Pass | **Time:** 18s | **Hesitation:** None; fairly easy to complete.
- **T5 Switch to Malay:** Pass | **Time:** 8s | **Hesitation:** None; super easy to find and toggle.
- **Ease rating:** 4.0 / 5
- **Feedback:** Very user-friendly once you get past the initial look of the new UI; would love more route options.

---

## Summary (Fill After All 5 Testers — Copy Into Report Section 2)

| Task | Completed (Pass / 5) | Avg Time (s) | Main Hesitation / Finding |
|---|---:|---:|---|
| T1 Route check | 4 / 5 | 48 | Struggled to find other locations; one tester gave up before locating the switcher. |
| T2 Yellow & symbols | 5 / 5 understood | — | All testers understood the color coding and symbols without prompting. |
| T3 Report hazard | 5 / 5 | 62 | New UI took a few seconds to scan at first, but testers found the flow quite intuitive. |
| T4 Confirm report | 5 / 5 | 18 | Fairly easy; testers located and tapped the confirmation option quickly. |
| T5 Switch to Malay | 5 / 5 | 9 | Super easy; testers spotted the language toggle right away. |

- **Average ease rating:** 4.2 / 5
- **Quick fixes (< 2 hrs, applied before freeze):** Make the start-location **"Change"** switcher more prominent on the Route Check screen (e.g., clearer label/hint explaining that only buildings with mapped paths from the selected start are shown).
- **Larger issues (logged as Future Work):** Full campus-wide routing between any pair of buildings (currently limited to 14 hand-mapped paths).

# NFR2: 30-photo face-blur test (FR5.2)

**Target (NFR2):** at least 80% of clearly visible faces in the test set are blurred.
**Owner:** Emmanuel (reassigned from Chen Xi on 8 Dec).
**Status:** not run yet. The photos are in the Google Drive "Test Photo" folder, which has not been shared with Emmanuel yet.

**No photos in this repo.** Only the numbers and notes below are committed. Delete the photos and the blurred copies from the phone and the computer after the run.

## Before the run

Write these down before running the test, so the answers are not chosen after seeing the results.

- What counts as a clearly visible face: (Emmanuel: write the rule before the run)
- For each photo, the number of clearly visible faces: the "Clear faces" column below.

## How to run it

The run uses `FaceBlurPhotoSetRun` (in `app/src/androidTest`). It puts each photo through the same steps as a report photo: `PhotoDecoder` (upright, at most 1600 px), then `FaceBlurProcessor` (ML Kit, on the phone). It is skipped in normal test runs because it finds no photos.

1. Build and install the app and its tests on a phone or emulator:
   `./gradlew installDebug installDebugAndroidTest`
2. Copy the 30 photos to the app's test folder:
   `adb push "<Test Photo folder>/." /sdcard/Android/data/my.edu.um.rainready/files/blur-test/`
3. Run it:
   `adb shell am instrument -w -e class my.edu.um.rainready.FaceBlurPhotoSetRun my.edu.um.rainready.test/androidx.test.runner.AndroidJUnitRunner`
4. Copy the results back:
   `adb pull /sdcard/Android/data/my.edu.um.rainready/files/blur-test-out`
   It has `results.csv` (photo, width, height, faces found, milliseconds) and a `_blurred.jpg` copy of each photo.
5. Look at each blurred copy and count the clearly visible faces that are blurred. Fill in the table.
6. Delete the photos from the phone:
   `adb shell rm -r /sdcard/Android/data/my.edu.um.rainready/files/blur-test /sdcard/Android/data/my.edu.um.rainready/files/blur-test-out`

Use `./gradlew installDebug`, not `connectedDebugAndroidTest`: the connected task removes the app after the run, and the results with it.

## Results

Phone or emulator: ( ) · Date: ( ) · App commit: ( )

| # | Photo | Clear faces (written before the run) | Faces ML Kit found | Clear faces blurred (by eye) | Notes (side view, small, dark, mask, false blur) |
|---|---|---|---|---|---|
| 1 | | | | | |
| 2 | | | | | |
| 3 | | | | | |
| 4 | | | | | |
| 5 | | | | | |
| 6 | | | | | |
| 7 | | | | | |
| 8 | | | | | |
| 9 | | | | | |
| 10 | | | | | |
| 11 | | | | | |
| 12 | | | | | |
| 13 | | | | | |
| 14 | | | | | |
| 15 | | | | | |
| 16 | | | | | |
| 17 | | | | | |
| 18 | | | | | |
| 19 | | | | | |
| 20 | | | | | |
| 21 | | | | | |
| 22 | | | | | |
| 23 | | | | | |
| 24 | | | | | |
| 25 | | | | | |
| 26 | | | | | |
| 27 | | | | | |
| 28 | | | | | |
| 29 | | | | | |
| 30 | | | | | |
| | **Total** | | | | |

**Result:** clear faces blurred ÷ clear faces = ( ) %. NFR2 is met if this is 80% or more.

Also note any blur on something that is not a face (false blurs) and the slowest photo time from `results.csv`.

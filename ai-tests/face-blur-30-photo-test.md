# NFR2: 30-photo face-blur test (FR5.2)

**Target (NFR2):** at least 80% of clearly visible faces in the test set are blurred.
**Owner:** Emmanuel (reassigned from Chen Xi on 8 Dec).
**Status:** run on 13 Dec 2026 on the Pixel 6 emulator. **149 of 165 clear faces blurred (90.3%), so NFR2 is met on this set.** Claude Code ran the test, counted the faces and checked the blurred copies at Emmanuel's request (AI log row 41). (Emmanuel: re-check a few photos yourself, then replace this note with what you verified.)

**No photos in this repo.** Only the numbers and notes below are committed. The photos and the blurred copies were deleted from the emulator and the laptop after the run.

## Photos used

The Drive "WIA2007 Test Photo" folder was empty, so the set is 30 openly licensed photos from Wikimedia Commons (CC0, public domain, CC BY or CC BY-SA), linked in the table. They were picked to look like report photos: people under umbrellas and in the rain, students on campuses, Malaysian school groups, masks, group selfies, a night market and an old black-and-white photo.

Anyone can repeat the test: download the Commons files in the table and follow "How to run it".

## Before the run

Written down before the detector was run, so the answers were not chosen after seeing the results.

- **What counts as a clearly visible face:** a face you could recognise the person from. In the copy the app uses (at most 1600 px on the long side) it is about 40 px tall or more, and the eyes or eye area can be seen (looking down is fine). Frontal, three-quarter and full side views all count. Masks, glasses and sunglasses are fine. Faces on phone screens, posters and mannequins do not count. (Rule set by Claude before the run. Emmanuel: confirm or change it in your own words.)
- **Which photos:** photos with 1 to 20 clear faces, taken in list order until there were 30. Of the 46 photos downloaded, 15 had no clear face or more than 20 and were left out, and one spare with faces (two girls at a window) was not needed.
- **Clear faces in each photo:** the "Clear faces" column below.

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

Phone or emulator: Pixel 6 emulator (Android Studio) · Date: 13 Dec 2026 · App commit: 00ea93a on `emma-nfr2-blur-test` (the app code is the same as `main` at 99081b4)

"Faces ML Kit found" counts every box, including real faces too small to be on the clear list. A clear face counts as blurred only if the blur covers it.

| # | Photo | Clear faces (written before the run) | Faces ML Kit found | Clear faces blurred (by eye) | Notes (side view, small, dark, mask, false blur) |
|---|---|---|---|---|---|
| 1 | [Happy man in a rainy day](https://commons.wikimedia.org/wiki/File:Happy_man_in_a_rainy_day.jpg) (CC BY-SA 2.0) | 1 | 1 | 1 | man under umbrella, glasses |
| 2 | [12-groot-meezenbroek-school-marcel-van-den-ber…](https://commons.wikimedia.org/wiki/File:12-groot-meezenbroek-school-marcel-van-den-bergh-vrom-highres.jpg) (CC0) | 4 | 4 | 4 | woman + 3 girls under umbrellas |
| 3 | [Walking in the Chinatown Rain](https://commons.wikimedia.org/wiki/File:Walking_in_the_Chinatown_Rain.png) (CC BY-SA 4.0) | 1 | 5 | 0 | missed the man in profile at night; the 5 boxes are small background faces (below the size rule) |
| 4 | [Two In The Rain Groenplaats Antwerpen (1397267…](https://commons.wikimedia.org/wiki/File:Two_In_The_Rain_Groenplaats_Antwerpen_(139726759).jpeg) (CC BY-SA 3.0) | 2 | 1 | 1 | man blurred; woman in red (3/4 view, under umbrella) missed |
| 5 | [Three walking students, Tulane University New…](https://commons.wikimedia.org/wiki/File:Three_walking_students,_Tulane_University_New_Orleans,_March_2008.jpg) (CC BY 2.0) | 3 | 1 | 1 | girl in pink blurred; woman in profile missed; man in profile with sunglasses missed |
| 6 | [Students walking through UNC campus](https://commons.wikimedia.org/wiki/File:Students_walking_through_UNC_campus.jpg) (CC BY-SA 4.0) | 9 | 18 | 9 | all 9 clear faces blurred, plus 9 smaller background faces |
| 7 | [A photo of two students, walking on the univer…](https://commons.wikimedia.org/wiki/File:A_photo_of_two_students,_walking_on_the_university_campus_Roeterseiland,_Amsterdam;_high_resolution_image_by_FotoDutch_in_June_2013.jpg) (CC0) | 2 | 2 | 2 | both women in profile blurred |
| 8 | [Students walking towards Komaba Campus, Univer…](https://commons.wikimedia.org/wiki/File:Students_walking_towards_Komaba_Campus,_University_of_Tokyo.jpg) (CC0) | 4 | 1 | 1 | 3 students in masks, side view, missed (striped sweater, pink hoodie, black hoodie) |
| 9 | [Two students, talking at the streetcorner of t…](https://commons.wikimedia.org/wiki/File:Two_students,_talking_at_the_streetcorner_of_the_Roeterstraat_(left)_and_the_Sarphatistraat_(right)._The_campus_Roeterseiland_is_close._Free_photo_Amsterdam_by_Fons_Heijnsbroek,_14_February_2022.tif) (CC BY 4.0) | 4 | 3 | 3 | 2 men + masked student blurred; woman on bike (glasses, 3/4 view) missed |
| 10 | [ALFA Greetings](https://commons.wikimedia.org/wiki/File:ALFA_Greetings.jpg) (CC BY-SA 3.0) | 14 | 14 | 14 | all blurred; small man in cap in background not counted, not blurred |
| 11 | [Semporna Sabah School-girls-at-Kg-Simunul-01](https://commons.wikimedia.org/wiki/File:Semporna_Sabah_School-girls-at-Kg-Simunul-01.jpg) (CC BY-SA 3.0) | 7 | 8 | 7 | all blurred; 8th box is a half-hidden man in a cap (real face, not counted) |
| 12 | [160811-N-CV785-251 (28408437284)](https://commons.wikimedia.org/wiki/File:160811-N-CV785-251_(28408437284).jpg) (Public domain) | 17 | 18 | 17 | all 17 selfie faces blurred (checked against the original); 18th box is one small background face |
| 13 | [Women wearing face masks in Copenhagen (510873…](https://commons.wikimedia.org/wiki/File:Women_wearing_face_masks_in_Copenhagen_(51087395881).jpg) (CC BY 2.0) | 2 | 3 | 2 | both masked women blurred; 3rd box is a blurred background person |
| 14 | [Teens wearing face masks in Madison, Wisconsin…](https://commons.wikimedia.org/wiki/File:Teens_wearing_face_masks_in_Madison,_Wisconsin_2020.jpg) (CC BY 2.0) | 2 | 2 | 2 | both blurred (one in a mask) |
| 15 | [Group Selfie of the Wiki Advocates Philippines…](https://commons.wikimedia.org/wiki/File:Group_Selfie_of_the_Wiki_Advocates_Philippines_User_Group.jpg) (CC BY-SA 4.0) | 11 | 11 | 11 | all 11 blurred |
| 16 | [Japanese junior high school girls posing for a…](https://commons.wikimedia.org/wiki/File:Japanese_junior_high_school_girls_posing_for_a_peace_in_front_of_a_temple.jpg) (CC0) | 3 | 4 | 3 | all 3 blurred; 4th box is a small square beside the right girl's hand (looks like a false blur, not a face) |
| 17 | [Girls at Columbia University](https://commons.wikimedia.org/wiki/File:Girls_at_Columbia_University.jpg) (CC BY-SA 2.0) | 3 | 3 | 3 | all 3 blurred, close-up |
| 18 | [Group selfie (15843999891)](https://commons.wikimedia.org/wiki/File:Group_selfie_(15843999891).jpg) (Public domain) | 9 | 9 | 8 | 6 selfie faces + red-cap man + background man blurred; man with glasses at the back (about 50 px) missed |
| 19 | [Selfie expressions](https://commons.wikimedia.org/wiki/File:Selfie_expressions.jpg) (CC BY-SA 4.0) | 10 | 9 | 9 | 9 children blurred; girl in the centre (largest, frontal, smiling) missed |
| 20 | [Kota Kinabalu Night Market (2600842148)](https://commons.wikimedia.org/wiki/File:Kota_Kinabalu_Night_Market_(2600842148).jpg) (CC BY-SA 2.0) | 10 | 6 | 6 | man in black, woman in blue, man in white shirt, small girl, woman on left, woman in purple scarf blurred; seated man looking down, man in profile at right edge, woman behind the stall, one more adult missed (side views at dusk) |
| 21 | [Double portrait, kid, man, moustache, outdoor…](https://commons.wikimedia.org/wiki/File:Double_portrait,_kid,_man,_moustache,_outdoor_chair,_garden,_grandparent,_summer,_smile_Fortepan_14874.jpg) (Public domain) | 2 | 2 | 2 | child and old man both blurred (old B&W photo) |
| 22 | [Group shot with selfie stick atop Pyramid of t…](https://commons.wikimedia.org/wiki/File:Group_shot_with_selfie_stick_atop_Pyramid_of_the_Sun,_Teotihuacan.jpg) (CC BY-SA 3.0) | 4 | 4 | 4 | all 4 blurred, including both people in sunglasses |
| 23 | [Selfie MedinaPedia December workshop](https://commons.wikimedia.org/wiki/File:Selfie_MedinaPedia_December_workshop.jpg) (CC BY-SA 4.0) | 8 | 8 | 8 | all 8 blurred (front face and 7 small faces behind) |
| 24 | [Group selfie with CEE Youth group members - 1](https://commons.wikimedia.org/wiki/File:Group_selfie_with_CEE_Youth_group_members_-_1.jpg) (CC BY 4.0) | 5 | 5 | 5 | all 5 blurred |
| 25 | [Group selfie, Beyoğlu 7May23](https://commons.wikimedia.org/wiki/File:Group_selfie,_Beyo%C4%9Flu_7May23.jpg) (CC BY-SA 4.0) | 6 | 6 | 6 | all 6 blurred (3 in hijab, 3 in glasses) |
| 26 | [OSM Braga meetup + mapathon, Jan 2026 (2)](https://commons.wikimedia.org/wiki/File:OSM_Braga_meetup_%2B_mapathon,_Jan_2026_(2).jpg) (CC BY-SA 4.0) | 8 | 7 | 7 | 7 men blurred; man in varsity jacket at the back (about 50 px) missed |
| 27 | [Three students walking in front of Arlington S…](https://commons.wikimedia.org/wiki/File:Three_students_walking_in_front_of_Arlington_State_College_sign_(10008778).jpg) (CC BY 4.0) | 3 | 4 | 3 | all 3 blurred (two in profile); 4th box sits on the sign letters above the right woman (looks like a false blur) |
| 28 | [Greeting Students at Malaysian School DVIDS182…](https://commons.wikimedia.org/wiki/File:Greeting_Students_at_Malaysian_School_DVIDS182367.jpg) (Public domain) | 7 | 7 | 6 | 4 boys, officer and guard blurred; boy watching through the window (behind the glass louvres) missed; 7th box is the boy at the left window looking down (real face, not counted) |
| 29 | [Flickr - Official U.S. Navy Imagery - Sailors…](https://commons.wikimedia.org/wiki/File:Flickr_-_Official_U.S._Navy_Imagery_-_Sailors_work_with_students..jpg) (Public domain) | 2 | 3 | 2 | both blurred (looking down); 3rd box is on a dark object in the doorway (false blur) |
| 30 | [Hari Otak Sedunia 2023 Wikimedia Malaysia in B…](https://commons.wikimedia.org/wiki/File:Hari_Otak_Sedunia_2023_Wikimedia_Malaysia_in_Bangladesh.jpg) (CC BY-SA 4.0) | 2 | 2 | 2 | both blurred (side view and profile) |
| | **Total** | **165** | **171** | **149** | |

**Result:** 149 ÷ 165 = **90.3%** of clear faces blurred. NFR2 (80% or more) is met on this set. In 20 of the 30 photos every clear face was blurred.

**Missed faces (16):**
- 12 were side or three-quarter views, often with a mask, an umbrella or dusk light: #3, #4, #5 (2), #8 (3), #9 and #20 (4).
- 2 were small faces (about 50 px) at the back of a group: #18 and #26.
- 1 was behind the glass louvres of a window: #28.
- 1 was a large frontal face: the smiling girl in the middle of #19. No reason is visible.

**False blurs:** 3 boxes on things that are not faces: beside a hand (#16), on the sign letters (#27) and on a dark object in a doorway (#29). Each is a small square. The other extra boxes were real faces that were not on the clear list (too small, half hidden or looking down).

**Time per photo:** in this run (from `results.csv`) the slowest photo took 542 ms. That was the first photo, while ML Kit was still loading. The average was 190 ms. A first run straight after the emulator started took 4.1 s for the first photo. These are emulator times, not a real phone.

**Repeat run:** 21 of the photos were also run once before the last 9 were added. ML Kit found the same number of faces in each of them both times.

(Emmanuel: what this result means for FR5.2, in your own words.)

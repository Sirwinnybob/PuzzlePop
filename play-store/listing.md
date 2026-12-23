# PuzzlePop on Google Play: listing and console answers

Everything to paste into the Play Console for version 1.0, plus how each piece of art was made.
The art is in this folder: `icon-512.png`, `feature-graphic.png`, `phone-*.png`, `tablet-*.png` (10-inch), `tablet7-*.png` (7-inch) and
`laptop-*.png` (Chromebook).

## Store settings

| Field | Value |
| --- | --- |
| App name | PuzzlePop |
| Package | io.github.sirwinnybob.puzzlepop |
| App or game | Game |
| Category | Puzzle |
| Price | $0.99 (paid app, no in-app purchases) |
| Contains ads | No |
| Privacy policy | https://github.com/Sirwinnybob/PuzzlePop/blob/main/docs/PRIVACY.md |
| Contact email | _Your choice: Play shows it publicly on the listing_ |
| Website (optional) | https://github.com/Sirwinnybob/PuzzlePop |

## English listing

**Short description** (77 of 80 characters)

> Turn your own photos into jigsaw puzzles. Safe kid mode, no ads, no tracking.

**Full description**

> Turn your favourite photos into jigsaw puzzles. Pick a picture from your gallery or take one with the camera, choose anywhere from 10 to 1000 pieces, and start. Your puzzles save as you go, so you can stop and come back later.
>
> MADE FOR PLAYING
> • Eight piece shapes, from chunky pieces for small hands to classic jigsaw cuts, hearts, ribbons and freeform
> • A tray that sorts loose pieces into edges, insides or one colour
> • The box picture in the corner, and a Peek button to see the whole picture
> • Hints when you're stuck: one piece and where it goes
> • Optional piece rotation for an extra challenge
> • Your best time for every photo and size
> • Confetti, or trumpets and fireworks, when you finish
>
> A KID MODE YOU CAN HAND OVER
> • Big pictures and three puzzle sizes, and nothing else to tap
> • Chunky pieces that pull into place when dropped close
> • A drawing table with crayons, paint, stamps and colouring pages, and every drawing can become a puzzle
> • The app pins itself to the screen, so little ones can't wander off into other apps
> • Time limits per sitting and per day, with a friendly break screen
> • A helper that shows the next piece if they get stuck
> • Grown-up settings stay behind your fingerprint or a PIN
>
> PRIVATE BY DESIGN
> PuzzlePop has no ads, no accounts, no analytics and no internet access. Your photos never leave your device.
>
> Works on Android 8 and newer, on tablets, phones and Chromebooks. In English and Korean.

**Release notes for 1.0**

> First release. Turn your photos into jigsaw puzzles, with a kid mode for little ones.

## Korean listing (optional)

The app is in Korean, so a Korean listing helps Korean-speaking buyers find it. Like the in-app Korean,
this was written with machine help; have a native speaker check it before you publish.

**짧은 설명** (39자)

> 내 사진으로 만드는 직소 퍼즐. 안전한 아이 모드, 광고와 추적 없음.

**자세한 설명**

> 좋아하는 사진으로 직소 퍼즐을 만들어 보세요. 갤러리에서 사진을 고르거나 카메라로 찍은 뒤, 10조각부터 1000조각까지 원하는 크기를 골라 바로 시작해요. 퍼즐은 자동으로 저장되니 언제든 멈췄다가 이어서 할 수 있어요.
>
> 즐겁게 맞추기
> • 작은 손에 맞는 큼직한 조각부터 클래식 직소, 하트, 리본, 자유형까지 여덟 가지 조각 모양
> • 남은 조각을 가장자리, 안쪽, 색깔별로 나눠 보여 주는 조각 상자
> • 구석에 보이는 상자 그림과 전체 그림을 잠깐 보는 엿보기 버튼
> • 막혔을 때 조각 하나와 들어갈 자리를 알려 주는 힌트
> • 더 어렵게 즐기고 싶다면 조각 회전
> • 사진과 크기마다 최고 기록 저장
> • 다 맞추면 색종이, 또는 트럼펫과 불꽃놀이
>
> 마음 놓고 건네줄 수 있는 아이 모드
> • 큰 사진과 세 가지 퍼즐 크기만 보여요
> • 가까이 놓으면 제자리로 쏙 들어가는 큼직한 조각
> • 크레용, 물감, 도장, 색칠 그림이 있는 그리기 책상. 그린 그림은 퍼즐로 만들 수 있어요
> • 화면 고정으로 아이가 다른 앱으로 나가지 못해요
> • 한 번에, 하루에 놀 수 있는 시간 제한과 쉬는 시간 화면
> • 막히면 다음 조각을 알려 주는 도우미
> • 어른 설정은 지문이나 PIN으로 잠겨 있어요
>
> 개인정보 보호
> PuzzlePop에는 광고, 계정, 분석 기능이 없고 인터넷도 사용하지 않아요. 사진은 기기 밖으로 나가지 않아요.
>
> Android 8 이상 태블릿, 휴대폰, 크롬북에서 사용할 수 있어요. 영어와 한국어를 지원해요.

## App content answers

| Console section | Answer |
| --- | --- |
| Privacy policy | The URL above |
| Ads | No ads |
| App access | All functionality is available without special access. (The grown-up PIN is created by the user on first launch.) |
| Content rating | Questionnaire: puzzle game, no violence, no user interaction or sharing, no purchases of digital goods, no location sharing. Expect Everyone / PEGI 3 / IARC 3+. |
| Target audience | Include ages under 5, 6–8 and 9–12 (it's built for young children) plus older ages. This puts the app under the Families policy. |
| Families: ads and SDKs | No ads, no third-party SDKs, no data collection |
| Data safety | Data collected: none. Data shared: none. (Photos and settings stay on the device and are never transmitted; the app has no internet permission.) |
| News app / Government / Financial / Health | No |

## Before publishing

- New personal developer accounts must run a closed test with at least 12 testers for 14 days in a row before production. Upload `app-release.aab` to the closed testing track first.
- Accept Play App Signing. Your existing release key (`~/.puzzlepop/puzzlepop-release.jks`) becomes the upload key; keep it backed up.
- Keep `app/build/outputs/mapping/release/mapping.txt` from each upload (Play asks for it for readable crash reports).
- A paid app can later be made free, but never the other way round.

## Remaking the art

```
tools/store_screenshots.py
```

This builds the debug app, takes every screenshot on an emulator in phone, 7-inch, 10-inch and laptop size, and
draws the frames and captions with PhotoCraft. It also remakes `feature-graphic.png` and the README's pictures.
It takes about 5 minutes and never touches a tablet or phone that is plugged in.

- Captions, colours and the order of the pictures: `SCENES` in the script. Then run it with `--frame-only`, which
  redraws them in seconds.
- Sample photos: `tools/store-photos/` (all CC0 or public domain; the README credits them). `01` is the newest in the library.
- What each screen shows: `app/src/debug/kotlin/com/family/puzzlepop/store/StoreSceneActivity.kt` (debug builds only).
- `--help` lists the options, such as `--only phone` and `--scenes play,library`.

Look the pictures over before uploading them. Upload `phone-*.png` as phone screenshots, `tablet7-*.png` as 7-inch
tablet, `tablet-*.png` as 10-inch tablet and `laptop-*.png` as Chromebook screenshots.

The icon is separate: `magick -background none -density 900 <(sed 's/viewBox="0 0 108 108"/viewBox="17 17 74 74"/' tools/launcher-icon/preview.svg) -resize 512x512 -depth 8 play-store/icon-512.png`

<img src="docs/icon.webp" width="112" align="right" alt="오목 아이콘">

# 오목 — 결투 오목 로그라이트

다섯을 이으면 돌이 날아가 상대를 때리는 결투 오목입니다. 재주 있는 돌을 주머니에 모으며 토끼부터 산신령까지, 산을 오릅니다.

**[소개 페이지](https://jeiel85.github.io/omok/)** · [Play 비공개 테스트 참여](https://play.google.com/apps/testing/com.jeiel85.omok)([테스터 그룹](https://groups.google.com/g/sitdory-tester) 가입 후) · [개인정보처리방침](https://jeiel85.github.io/omok/privacy.html)

| 영어 이름 | 장르 | 기기 | 기술 | 상태 |
|---|---|---|---|---|
| Omok Duel | 결투 오목 로그라이트 | Android 8.0 이상 | Kotlin · libGDX | Google Play 비공개 테스트 |

- 패키지: `com.jeiel85.omok` (디버그는 `.debug`). Google Play 비공개 테스트에 올립니다([docs/PLAY_RELEASE.md](docs/PLAY_RELEASE.md)). GitHub에는 소스만 있고 APK는 내지 않습니다.
- 0.2.1까지는 13줄 판에서 컴퓨터와 한 판씩 두는 보통 오목이었습니다. 0.3.0에서 규칙·그림·소리·엔진을 모두 새로 만들었습니다([docs/DECISIONS.md](docs/DECISIONS.md)).

![화면](docs/screens.jpg)

## 놀이

- **한 번에 두 알**: 손에 든 세 알 가운데 골라 9줄 판에 놓습니다. 두 알을 놓으면 상대가 둡니다.
- **다섯이 이어지면** 돌이 날아가 상대를 때리고 판에서 사라집니다. 두 줄을 한꺼번에 이으면 줄마다 두 배로 때립니다. 상대가 다섯을 이으면 내가 맞습니다.
- **기운**: 셋이나 넷을 만들면 차고, 여섯이 차면 한 알을 더 둡니다.
- **재주 있는 돌 11가지**: 잇단 돌, 폭약 돌, 홀림 돌, 바람 돌… 이길 때마다 하나를 주머니에 담거나, 보통 돌을 버려 좋은 돌이 더 자주 나오게 하거나, 차를 마셔 체력을 채웁니다.
- **상대 11명**: 연잎으로 막는 두꺼비, 돌을 물어 가는 까치, 한 줄을 쓸어 버리는 도깨비, 구름으로 판을 가리는 용. 산신령을 이기면 더 센 상대로 다시 시작합니다.
- 체력이 다하면 끝나며, 광고를 보고(광고를 없앤 사람은 바로) 한 번 체력 반으로 다시 일어날 수 있습니다.
- **돌방**에서 엽전으로 채비 6종을 갖추고, 길에서 만날 새 돌을 엽니다.
- **과제** 30개가 셋씩 걸립니다. 놀던 중에 끝내면 바로 엽전을 받고, 새 과제는 그 판이 끝난 뒤에 옵니다.
- 산신령을 넘은 **둘째 바퀴**부터는 상대마다 다른 상대의 재주를 하나씩 더 배워 옵니다.

## 구조

규칙과 화면을 나눈 두 층입니다. 화면은 규칙(`Run`)이 내놓는 사건(`Event`)만 듣고, 하나씩 차례로 그림·소리·진동으로 보여 줍니다. 규칙은 화면 없이 시험하고, 봇이 화면 없이 수백 번 오를 수 있습니다. 안드로이드에 관한 것은 `Host`·`Trade` 인터페이스 너머에 있어, 같은 게임이 PC 창에서도 그대로 돌고 그 창에서 화면을 찍습니다.

| 모듈 / 꾸러미 | 책임 |
| --- | --- |
| `game` `core/Rules.kt` | 균형을 정하는 숫자, 돌과 상대의 목록 |
| `game` `core/Board.kt` | 판: 이어진 줄 찾기, 자리마다의 값어치 |
| `game` `core/Run.kt` | 한 번 오르기: 두 알 놓기, 돌의 재주, 때리기, 상대의 수와 재주, 주머니 |
| `game` `core/Save.kt`, `Breaks.kt` | 오른 뒤에 남는 것(기록·엽전·채비·연 돌·만난 상대) / 전면 광고 간격 |
| `game` `core/Goals.kt` | 과제 목록과 세는 법, 판을 지켜보며 세기(`Watch`) |
| `game` `core/Bots.kt` | 솜씨가 다른 손 셋으로 균형 재기 |
| `game` `view/Game.kt` | 어느 화면이 떠 있는지와 그 단추들, 저장 |
| `game` `view/Table.kt`, `Bits.kt` | 결투의 모습과 손맛(차례로 보여 주기, 날아가는 돌, 멈춤·흔들림), 먼지와 조각과 글자 |
| `game` `view/Tasks.kt` | 과제 줄과, 끝냈을 때 내려오는 알림 |
| `game` `view/Ui.kt`, `Kit.kt`, `Ears.kt`, `Words.kt` | 단추와 판 / 그림·글자·도형 / 소리와 음악 / 이름과 설명 |
| `app` | 안드로이드 껍데기, 광고(`shop/Ads.kt`)와 결제(`shop/Shop.kt`) |
| `desktop` | PC 창, 스스로 두는 모습과 모든 화면을 찍는 도구 |

저장(`duel` SharedPreferences)은 `save`(`2;가장 많이 이긴 수;끝낸 수;엽전;채비…;연 돌…;상대마다 이긴 수…`), `run`(하던 판), `goals`(`1;끝냈는지…;걸린 셋;얼마나 했는지`), `sound`, `music`, `feel`입니다. 광고를 없앴는지는 전부터 쓰던 `play`의 `noads`에 그대로 있습니다. 0.2.1까지의 승패와 두던 판은 규칙이 달라 이어 쓰지 않습니다.

## 만들고 확인하기

```powershell
.\gradlew.bat :game:test                       # 규칙과 저장, 솜씨 순서(아무 데나 < 조금 봄 < 잘 봄)
.\gradlew.bat :desktop:play                    # PC 창에서 해 보기
.\gradlew.bat :app:assembleDebug
```

- `tools/film.sh <seed> <부터> <까지> <간격> [몇째 상대]`, `tools/film.sh pages`: 창 없이 찍어 `build/film/sheet.jpg`로 모읍니다. 먼저 `:desktop:path`를 빌드합니다.
- `.\gradlew.bat :desktop:play --args="monkey <seed> <분>"`: 창 없이 아무 단추나 누르고 아무 데나 끌며 그만큼 논 뒤, 멈추거나 없는 소리를 찾거나 누를 것이 없어지면 마지막에 한 일과 함께 오류로 끝납니다.
- `tools/play.py`: 에뮬레이터에서 처음부터 끝까지 눌러 봅니다. GitHub Actions `check`가 디버그판과 배포판을 나눠 돌립니다.
- 그림: `art/STYLE.md`가 기준이고 `art/new/`가 원본입니다(이미지 생성 도구로 그림). `tools/art.py`가 오려 `assets/gfx`에 넣고, `tools/brush.py`가 단추·판의 종이와 제목 붓글씨를 만듭니다.
- 소리: `tools/sound.py`가 전부 합성합니다(가야금, 대금, 장구, 징, 바둑돌. 녹음이나 외부 음원 없음).
- 글꼴: Black Han Sans, Pretendard의 일부(SIL OFL 1.1, `assets/fonts/OFL-*.txt`).

광고는 Google의 시험용 ID라 수익이 없고, `remove_ads` 상품은 아직 등록하지 않았습니다. 진짜로 켜기 전에 할 일은 [BACKLOG.md](BACKLOG.md)에 있습니다.

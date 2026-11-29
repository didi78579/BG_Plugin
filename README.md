# McRoyale: 1단계 총기 시스템

Paper 26.2 (Java 25) 용 플러그인입니다. `McRoyale-0.1.0.jar` 를 서버의 `plugins` 폴더에 넣으면 됩니다.

## 총기 17종

| 분류 | 총 (id) | 탄약 |
|---|---|---|
| 권총 | Glock 17 (`glock17`), M1911 (`m1911`), Desert Eagle (`desert_eagle`) | 9mm / .45 ACP / .50 AE |
| 기관단총 | MP5 (`mp5`), KRISS Vector (`vector`) | 9mm / .45 ACP |
| 산탄총 | Remington 870 (`remington870`), Benelli M4 (`benelli_m4`), Saiga-12 (`saiga12`) | 12게이지 |
| 소총 | AK-47, M4A1, HK416, SCAR-H, Mk 14 EBR, Kar98k, AWM | 7.62mm / 5.56mm / .300 매그넘 |
| 기관총 | M249 (`m249`), PKM (`pkm`) | 5.56mm / 7.62mm |

파츠 17종: 레드 도트, 홀로, 2/4/6/8배율, 소음기, 보정기, 소염기, 초크, 수직/앵글 손잡이, 대용량/퀵드로우/대용량 퀵드로우 탄창, 전술 개머리판, 칙패드.

## 조작

- 좌클릭: 사격. 연사 총은 클릭 한 번에 약 0.23초 동안 이어서 쏘므로, 빠르게 연타하면 끊김 없이 연사됩니다
  (마인크래프트는 왼쪽 버튼을 누르고 있는지 서버에 알려주지 않습니다)
- 우클릭 누르고 있기: 조준 (조준경 배율만큼 시야 확대, 탄퍼짐 감소). `config.yml` 의 `aim-mode: toggle` 로 바꾸면 누를 때마다 켜고 끄기
- F: 장전. 탄창에 남은 탄은 그대로 두고 모자란 만큼만 인벤토리에서 채웁니다
- 웅크리고 F: 발사 모드 변경 (단발, 점사, 연사)
- 웅크리고 Q: 파츠 창 (클릭해서 분리, 파츠를 들고 클릭해서 장착)
- 인벤토리에서 파츠를 총 위에 놓아도 장착됩니다

3인칭 자세는 ModelEngine 모션으로 처리합니다. 총을 들면 다른 사람 눈에는 내 스킨을 입은 모델로 바뀌어서 양손 파지, 조준, 사격 반동, 장전 모션을 보여줍니다 (내 화면에서는 안 보이니 `/gun pose` 로 마네킹을 세워 확인).
ModelEngine R4.1.1 의 플레이어 스킨 팔다리는 26.3 에서 셰이더 오류가 나서 서버와 클라이언트는 26.2 를 씁니다. 26.3 을 쓰려면 `GUNNER_MODE=soldier python3 tools/playermodel.py` 로 전투복 모델을 만들고 `strip-shaders: true`.
ModelEngine 이 없으면 바닐라처럼 한 손으로 듭니다. ModelEngine 리소스팩은 플러그인이 포트 25580 으로 따로 내려주므로, 외부 친구가 접속하려면 방화벽에서 TCP 25580 도 열어야 합니다.
예전 버전에서 받은 총은 손에 들면 자동으로 새 형식으로 바뀝니다.

정조준 시야 확대는 마크 설정의 "시야 효과(FOV Effects)"가 켜져 있어야 보입니다.

## 명령어 (OP)

- `/gun kit <총>`: 총 + 탄창 3개 분량 탄약
- `/gun give <총>`, `/gun ammo <탄약> [수량]`, `/gun part <파츠>`
- `/gun list`, `/gun reload` (설정 파일 다시 읽기)

## 설정 파일 (plugins/McRoyale/)

- `guns.yml`: 총마다 피해량, 연사력, 탄창, 장전 시간, 사거리, 탄퍼짐, 반동, 발사 모드, 장착 가능한 파츠 칸
- `attachments.yml`: 파츠 효과와 호환되는 총 분류
- `ammo.yml`: 탄약 종류와 아이템 모양
- `config.yml`: 정조준/이동/점프 탄퍼짐 배율, 크리에이티브 무한 탄약 등

권총 3종은 리소스팩 3D 모델이 있습니다 (`assets/README.md` 참고). 리소스팩이 없는 총은 바닐라 아이템(괭이 등) 모양으로 보입니다. 리소스팩 없이 접속하면 모델이 있는 총은 보라색/검은색 블록으로 보이니, 서버에서 `dist/McRoyale-pack.zip` 을 내려주세요.

## 빌드

JDK 25 이상이 필요합니다.

```
gradlew.bat build      # Windows
./gradlew build        # macOS / Linux
```

결과물: `build/libs/McRoyale-0.1.0.jar`

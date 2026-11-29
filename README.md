# McRoyale: 1단계 총기 시스템

Paper 26.3 (Java 25) 용 플러그인입니다. `McRoyale-0.1.0.jar` 를 서버의 `plugins` 폴더에 넣으면 됩니다.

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

- 우클릭: 사격 (연사 총은 누르고 있으면 계속 발사)
- 좌클릭: 정조준 (조준경 배율에 따라 시야 확대, 탄퍼짐 감소)
- F: 장전 / 웅크리고 F: 발사 모드 변경 (단발, 점사, 연사)
- 웅크리고 좌클릭: 파츠 창 (클릭해서 분리, 파츠를 들고 클릭해서 장착)
- 인벤토리에서 파츠를 총 위에 놓아도 장착됩니다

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

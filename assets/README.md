# 총기 아트 / 3D 모델

`tools/gunmodels.py` 로 생성합니다. 수치나 부품을 바꾸려면 스크립트를 고치고 다시 실행하세요.

```
python tools/gunmodels.py assets     # numpy, Pillow 필요
```

## 폴더

| 경로 | 내용 |
|---|---|
| `art/` | 미리보기 렌더(`*_preview.png`), 아이콘 8배 확대본, 한 장 요약(`pistols_sheet.png`) |
| `models/modelengine/*.bbmodel` | Blockbench 프로젝트 (ModelEngine 용). 텍스처 포함, 모션 예시 포함 |
| `resourcepack/` | 손에 드는 3D 모델 + 인벤토리 2D 아이콘 리소스팩 원본 |
| `../dist/McRoyale-pack.zip` | 위 리소스팩을 묶은 파일 (서버 배포용, `.sha1` 포함) |

## 부품(본) 구조

장전, 사격 모션을 만들 수 있게 부품마다 본을 나눴습니다. 본의 기준점(pivot)도 움직임에 맞게 잡혀 있습니다.

```
root          전체 (손목 회전용, 손잡이 근처 기준)
├ frame       프레임, 손잡이, 방아쇠울
├ slide       슬라이드 (뒤로 젖혀지는 부분) + 가늠자/가늠쇠
├ barrel      총열
├ magazine    탄창 (아래로 빠짐)
├ trigger     방아쇠
└ hammer      공이치기 (M1911, Desert Eagle)
```

`.bbmodel` 에는 예시 애니메이션 3개가 들어 있습니다.

- `shoot`: 슬라이드 후퇴, 방아쇠, 반동으로 총 들림 (0.2초)
- `reload`: 총을 기울이고 탄창 빼서 새 탄창 넣기 (1.6초)
- `reload_empty`: 빈 탄창 장전, 슬라이드가 젖혀진 상태에서 마지막에 놓임 (2.0초)

## 1인칭 손 모델과 ModelEngine 의 역할

- **1인칭(내 화면)에서 손에 든 총**은 리소스팩 아이템 모델로 보입니다. ModelEngine 은 엔티티에 모델을 붙이는 플러그인이라 1인칭 손 위치에는 그릴 수 없습니다.
- **ModelEngine** 은 3인칭 모션(다른 플레이어가 볼 때), 바닥에 떨어진 총, 전시용 모델 등에 씁니다. `.bbmodel` 을 `plugins/ModelEngine/blueprints/` 에 넣고 `/meg reload` 하면 됩니다.
- 1인칭 장전 모션이 필요하면 같은 본 구조로 프레임별 아이템 모델을 만들어 장전 중에 바꿔 끼우는 방식으로 이어갈 수 있습니다.

## 1인칭 모션 (리소스팩)

1인칭에서는 키 입력에 따라 총의 자세가 바로 바뀝니다. 서버를 거치지 않아서 지연이 없습니다.

| 모델 | 언제 |
|---|---|
| `<총>.json` | 기본 |
| `<총>_hip_fire.json` | 좌클릭(사격) 중: 총이 들리고 슬라이드가 뒤로 |
| `<총>_ads.json` | 우클릭(조준) 중: 화면 가운데로 끌어와 가늠자 정렬 |
| `<총>_ads_fire.json` | 조준 중 사격 |

3인칭에는 키 입력 조건을 쓰지 않습니다 (보는 사람의 키가 기준이 되기 때문).

## 손에 든 위치 조정

`resourcepack/assets/mcroyale/models/item/<총>.json` 의 `display` 값이 1인칭/3인칭 위치입니다. 실제 게임 화면을 보면서 맞춰야 하는 값이라, Blockbench 에서 Java 모델로 열어 Display 탭에서 조정하는 것이 가장 빠릅니다.

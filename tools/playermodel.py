"""
ModelEngine 총잡이 모델(mcroyale_gunner.bbmodel) 생성기.

뼈 구조 (Blockbench 좌표, 16 = 1블록, 발이 y=0, 정면이 -z(북쪽), 오른쪽이 +x)
  root
    body                몸통
    h_upper             머리 방향(좌우, 위아래)을 따라가는 상체 묶음 → 조준 방향으로 팔이 같이 돎
      head              머리
      rarm              오른팔
        ir_gun          오른손에 든 아이템 (지금 들고 있는 총)
      larm              왼팔
    rleg / lleg         다리

두 가지 모드:
  player (기본)   플레이어 스킨. 뼈 이름에 phead_/pbody_/prarm_/plarm_/prleg_/plleg_ 를 붙이면
                  ModelEngine 이 스킨으로 그림. 코어 셰이더가 필요해서 26.2 까지 동작 (R4.1.1 은 26.3 미지원)
  soldier         전투복 캐릭터. 큐브 + 텍스처로 그려서 셰이더가 필요 없음 (GUNNER_MODE=soldier)
모션: hold, aim, shoot, aim_shoot, reload, walk, idle. Blockbench 에서 열어 고칠 수 있다.
회전 값은 Blockbench 애니메이션 기준(x -90 = 팔을 앞으로 듦).
"""
import json
import os
import sys
import uuid

from PIL import Image, ImageDraw

MODE = os.environ.get("GUNNER_MODE", "player")
PLAYER_TAGS = {"body": "pbody_", "head": "phead_", "rarm": "prarm_", "larm": "plarm_", "rleg": "prleg_", "lleg": "plleg_"}


def bn(name):
    """논리 이름 → 실제 뼈 이름"""
    return PLAYER_TAGS.get(name, "") + name if MODE == "player" else name

BONES = [
    # name, origin, parent
    ("root", [0, 0, 0], None),
    ("body", [0, 24, 0], "root"),
    ("h_upper", [0, 22, 0], "root"),
    ("head", [0, 24, 0], "h_upper"),
    ("rarm", [5, 22, 0], "h_upper"),
    ("ir_gun", [6, 12, 0], "rarm"),
    ("larm", [-5, 22, 0], "h_upper"),
    ("rleg", [1.9, 12, 0], "root"),
    ("lleg", [-1.9, 12, 0], "root"),
]

R, L = "rarm", "larm"

# 자세 (팔 회전). 오른팔은 +x 에 있어서 y 를 음수로 돌리면 몸 가운데로 모인다
HOLD = {R: (-70, -20, 0), L: (-65, 35, 0)}
AIM = {R: (-90, -15, 0), L: (-88, 38, 0)}


def kick(base, up=12, t_peak=0.04, length=0.2):
    """사격 반동: 팔이 위로 튀었다가 돌아옴"""
    out = {}
    for bone, (x, y, z) in base.items():
        out[bone] = {"rotation": [(0, (x, y, z)), (t_peak, (x - up, y, z)), (length, (x, y, z))]}
    return out


def hold_anim(pose):
    return {bone: {"rotation": [(0, rot)]} for bone, rot in pose.items()}


ANIMS = {
    "hold": {"loop": "hold", "length": 0.05, "bones": hold_anim(HOLD)},
    "aim": {"loop": "hold", "length": 0.05, "bones": hold_anim(AIM)},
    "shoot": {"loop": "once", "length": 0.2, "bones": kick(HOLD, 14)},
    "aim_shoot": {"loop": "once", "length": 0.18, "bones": kick(AIM, 9, 0.035, 0.18)},
    "reload": {
        "loop": "once", "length": 1.6,
        "bones": {
            # 총을 내려 기울이고, 왼손이 아래로 내려가 탄창을 갈고 돌아옴
            R: {"rotation": [(0, HOLD[R]), (0.2, (-55, -25, 20)), (1.35, (-55, -25, 20)), (1.6, HOLD[R])]},
            L: {"rotation": [(0, HOLD[L]), (0.2, (-55, 30, 0)), (0.45, (-15, 10, 0)), (0.75, (-15, 10, 0)),
                             (1.0, (-55, 30, 0)), (1.35, (-60, 30, 0)), (1.6, HOLD[L])]},
        },
    },
    "walk": {
        "loop": "loop", "length": 0.8,
        "bones": {
            "rleg": {"rotation": [(0, (30, 0, 0)), (0.4, (-30, 0, 0)), (0.8, (30, 0, 0))]},
            "lleg": {"rotation": [(0, (-30, 0, 0)), (0.4, (30, 0, 0)), (0.8, (-30, 0, 0))]},
        },
    },
    "idle": {
        "loop": "loop", "length": 1.0,
        "bones": {
            "rleg": {"rotation": [(0, (0, 0, 0))]},
            "lleg": {"rotation": [(0, (0, 0, 0))]},
        },
    },
}


# 큐브 (논리 뼈 이름 → from, to). 플레이어 바닐라 체형과 같은 크기
CUBES = {
    "body": ([-4, 12, -2], [4, 24, 2]),
    "head": ([-4, 24, -4], [4, 32, 4]),
    "rarm": ([4, 12, -2], [8, 24, 2]),
    "larm": ([-8, 12, -2], [-4, 24, 2]),
    "rleg": ([-0.1, 0, -2], [3.9, 12, 2]),
    "lleg": ([-3.9, 0, -2], [0.1, 12, 2]),
}
FACES = ["north", "south", "east", "west", "up", "down"]
TEX = 64

PAL = {
    "camo": [(86, 98, 60), (64, 74, 44), (118, 112, 76), (48, 54, 36)],
    "skin": (190, 146, 112), "skin_dark": (160, 118, 90), "eye": (34, 30, 28),
    "helmet": (80, 92, 56), "helmet_dark": (62, 72, 44), "strap": (40, 40, 36),
    "vest": (108, 100, 70), "vest_dark": (84, 78, 54), "pouch": (96, 90, 62),
    "glove": (42, 42, 40), "boot": (36, 34, 32), "belt": (52, 48, 38),
}


def face_size(frm, to, face):
    dx, dy, dz = (round(to[i] - frm[i]) for i in range(3))
    return {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy),
            "up": (dx, dz), "down": (dx, dz)}[face]


def layout():
    """선반 방식으로 64x64 에 면을 배치. (뼈, 면) → (x, y, w, h)"""
    out, x, y, row = {}, 0, 0, 0
    for bone, (frm, to) in CUBES.items():
        for f in FACES:
            w, h = face_size(frm, to, f)
            if x + w > TEX:
                x, y, row = 0, y + row, 0
            out[(bone, f)] = (x, y, w, h)
            x += w
            row = max(row, h)
    assert y + row <= TEX, "텍스처가 모자람"
    return out


def camo(rnd, w, h):
    base = [[PAL["camo"][0]] * w for _ in range(h)]
    for _ in range(max(2, w * h // 10)):
        c = PAL["camo"][rnd.randint(1, 3)]
        cx, cy = rnd.randrange(w), rnd.randrange(h)
        for _ in range(rnd.randint(2, 4)):
            base[cy][cx] = c
            cx = min(w - 1, max(0, cx + rnd.choice([-1, 0, 1])))
            cy = min(h - 1, max(0, cy + rnd.choice([-1, 0, 1])))
    return base


def paint_face(bone, face, w, h, rnd):
    px = camo(rnd, w, h)
    side = face in ("north", "south", "east", "west")
    if bone == "head":
        for yy in range(h):
            for xx in range(w):
                if face == "up" or (side and yy < 3) or (face in ("south", "east", "west") and yy < 5):
                    px[yy][xx] = PAL["helmet"] if (xx + yy) % 5 else PAL["helmet_dark"]
                elif face == "down":
                    px[yy][xx] = PAL["skin_dark"]
                else:
                    px[yy][xx] = PAL["skin"]
        if side and face != "north":
            for xx in range(w):
                px[5][xx] = PAL["skin_dark"] if face == "south" else px[5][xx]
        if face == "north":  # 얼굴 (정면 -z)
            px[3] = [PAL["helmet_dark"]] * w
            px[4][2] = px[4][5] = PAL["eye"]
            px[6][3] = px[6][4] = PAL["skin_dark"]
            px[7][0] = px[7][w - 1] = PAL["strap"]
        if face in ("east", "west"):
            for yy in range(3, h):
                px[yy][4] = PAL["strap"]
    elif bone == "body":
        if face in ("north", "south"):
            for yy in range(1, 9):
                for xx in range(w):
                    px[yy][xx] = PAL["vest"] if (xx + 2 * yy) % 7 else PAL["vest_dark"]
            if face == "north":
                for xx in (1, 2, 5, 6):
                    for yy in (5, 6, 7):
                        px[yy][xx] = PAL["pouch"]
            px[9] = [PAL["belt"]] * w
        elif face in ("east", "west"):
            for yy in range(1, 9):
                px[yy][1] = px[yy][2] = PAL["vest_dark"]
            px[9] = [PAL["belt"]] * w
    elif bone in ("rarm", "larm"):
        for yy in range(max(0, h - 3), h):
            for xx in range(w):
                if side:
                    px[yy][xx] = PAL["glove"]
        if face == "down":
            px = [[PAL["glove"]] * w for _ in range(h)]
        if side:
            px[h - 4] = [PAL["skin"]] * w  # 장갑 위 손목
    elif bone in ("rleg", "lleg"):
        if side:
            for yy in range(h - 3, h):
                px[yy] = [PAL["boot"]] * w
            if face in ("north",):
                px[5][1] = px[5][2] = PAL["camo"][3]
        if face == "down":
            px = [[PAL["boot"]] * w for _ in range(h)]
    return px


def make_texture():
    import random
    rnd = random.Random(7)
    lay = layout()
    img = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
    for (bone, face), (x, y, w, h) in lay.items():
        px = paint_face(bone, face, w, h, rnd)
        for yy in range(h):
            for xx in range(w):
                img.putpixel((x + xx, y + yy), px[yy][xx] + (255,))
    return img, lay


def uid():
    return str(uuid.uuid4())


def build():
    import base64
    import io
    ids = {name: uid() for name, _, _ in BONES}
    nodes = {}
    for name, origin, parent in BONES:
        nodes[name] = {
            "name": bn(name), "origin": origin, "rotation": [0, 0, 0], "color": 0, "uuid": ids[name],
            "export": True, "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": [],
        }
    img, lay = make_texture()
    elements = []
    for name, (frm, to) in CUBES.items():
        eid = uid()
        faces = {}
        for f in FACES:
            x, y, w, h = lay[(name, f)]
            faces[f] = {"uv": [x, y, x + w, y + h], "texture": 0}
        elements.append({"name": name, "box_uv": False, "rescale": False, "locked": False,
                         "from": frm, "to": to, "autouv": 0, "color": 0, "origin": [0, 0, 0], "faces": faces,
                         "type": "cube", "uuid": eid})
        nodes[name]["children"].append(eid)
    for name, _, parent in BONES:
        if parent:
            nodes[parent]["children"].append(nodes[name])

    animations = []
    for aname, spec in ANIMS.items():
        animators = {}
        for bone, channels in spec["bones"].items():
            kfs = []
            for channel, frames in channels.items():
                for t, v in frames:
                    kfs.append({"channel": channel, "data_points": [{"x": v[0], "y": v[1], "z": v[2]}],
                                "uuid": uid(), "time": t, "color": -1, "interpolation": "linear"})
            animators[ids[bone]] = {"name": bn(bone), "type": "bone", "keyframes": kfs}
        animations.append({
            "uuid": uid(), "name": aname, "loop": spec["loop"], "override": False, "length": spec["length"],
            "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "",
            "loop_delay": "", "animators": animators,
        })

    buf = io.BytesIO()
    img.save(buf, "PNG")
    return {
        "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
        "name": "mcroyale_gunner", "model_identifier": "mcroyale_gunner", "visible_box": [1, 2, 0],
        "variable_placeholders": "", "variable_placeholder_buttons": [], "timeline_setups": [],
        "unhandled_root_fields": {}, "resolution": {"width": TEX, "height": TEX},
        "elements": elements, "outliner": [nodes["root"]], "animations": animations,
        "textures": [{
            "path": "", "name": "gunner.png", "folder": "", "namespace": "", "id": "0", "width": TEX,
            "height": TEX, "uv_width": TEX, "uv_height": TEX, "particle": False, "use_as_default": False,
            "layers_enabled": False, "sync_to_project": "", "render_mode": "default", "render_sides": "auto",
            "frame_time": 1, "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False,
            "visible": True, "internal": True, "saved": True, "uuid": uid(),
            "source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode(),
        }],
    }, img


def main(repo):
    global MODE
    MODE = "soldier"
    soldier, _ = build()
    soldier["name"] = soldier["model_identifier"] = "mcroyale_gunner_soldier"
    sdata = json.dumps(soldier, ensure_ascii=False, indent=1)
    for path in [os.path.join(repo, "assets", "models", "modelengine", "mcroyale_gunner_soldier.bbmodel"),
                 os.path.join(repo, "src", "main", "resources", "modelengine", "mcroyale_gunner_soldier.bbmodel")]:
        with open(path, "w", encoding="utf-8") as f:
            f.write(sdata)
        print("wrote", path)
    MODE = os.environ.get("GUNNER_MODE", "player")
    model, img = build()
    data = json.dumps(model, ensure_ascii=False, indent=1)
    img.save(os.path.join(repo, "assets", "art", "gunner_texture.png"))
    img.resize((TEX * 8, TEX * 8), Image.NEAREST).save(os.path.join(repo, "assets", "art", "gunner_texture_x8.png"))
    for path in [os.path.join(repo, "assets", "models", "modelengine", "mcroyale_gunner.bbmodel"),
                 os.path.join(repo, "src", "main", "resources", "modelengine", "mcroyale_gunner.bbmodel")]:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(data)
        print("wrote", path)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), ".."))

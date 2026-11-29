"""
ModelEngine 플레이어 모델(mcroyale_gunner.bbmodel) 생성기.

뼈 구조 (Blockbench 좌표, 16 = 1블록, 발이 y=0, 정면이 -z(북쪽), 오른쪽이 +x)
  root
    pbody_body          몸통 (플레이어 스킨)
    h_upper             머리 방향(좌우, 위아래)을 따라가는 상체 묶음 → 조준 방향으로 팔이 같이 돎
      phead_head        머리
      prarm_rarm        오른팔
        ir_gun          오른손에 든 아이템 (지금 들고 있는 총)
      plarm_larm        왼팔
    prleg_rleg / plleg_lleg  다리

p*_ 뼈는 큐브 없이 위치만 있으면 ModelEngine 이 플레이어 스킨으로 팔다리를 그린다.
모션: hold, aim, shoot, aim_shoot, reload, walk, idle. Blockbench 에서 열어 고칠 수 있다.
회전 값은 Blockbench 애니메이션 기준(x -90 = 팔을 앞으로 듦).
"""
import json
import os
import sys
import uuid

BONES = [
    # name, origin, parent
    ("root", [0, 0, 0], None),
    ("pbody_body", [0, 24, 0], "root"),
    ("h_upper", [0, 22, 0], "root"),
    ("phead_head", [0, 24, 0], "h_upper"),
    ("prarm_rarm", [5, 22, 0], "h_upper"),
    ("ir_gun", [6, 12, 0], "prarm_rarm"),
    ("plarm_larm", [-5, 22, 0], "h_upper"),
    ("prleg_rleg", [1.9, 12, 0], "root"),
    ("plleg_lleg", [-1.9, 12, 0], "root"),
]

R, L = "prarm_rarm", "plarm_larm"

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
            "prleg_rleg": {"rotation": [(0, (30, 0, 0)), (0.4, (-30, 0, 0)), (0.8, (30, 0, 0))]},
            "plleg_lleg": {"rotation": [(0, (-30, 0, 0)), (0.4, (30, 0, 0)), (0.8, (-30, 0, 0))]},
        },
    },
    "idle": {
        "loop": "loop", "length": 1.0,
        "bones": {
            "prleg_rleg": {"rotation": [(0, (0, 0, 0))]},
            "plleg_lleg": {"rotation": [(0, (0, 0, 0))]},
        },
    },
}


# 자리 표시용 큐브 (p*_ 뼈 안의 큐브는 ModelEngine 이 무시함. Blockbench 에서 보기 편하라고 넣음)
CUBES = {
    "pbody_body": ([-4, 12, -2], [4, 24, 2]),
    "phead_head": ([-4, 24, -4], [4, 32, 4]),
    "prarm_rarm": ([4, 12, -2], [8, 24, 2]),
    "plarm_larm": ([-8, 12, -2], [-4, 24, 2]),
    "prleg_rleg": ([-0.1, 0, -2], [3.9, 12, 2]),
    "plleg_lleg": ([-3.9, 0, -2], [0.1, 12, 2]),
}
# 1x1 투명 PNG
BLANK_PNG = ("data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGNgYGBgAAAABQABpfZF"
             "QAAAAABJRU5ErkJggg==")


def uid():
    return str(uuid.uuid4())


def build():
    ids = {name: uid() for name, _, _ in BONES}
    nodes = {}
    for name, origin, parent in BONES:
        nodes[name] = {
            "name": name, "origin": origin, "rotation": [0, 0, 0], "color": 0, "uuid": ids[name],
            "export": True, "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": [],
        }
    elements = []
    for name, (frm, to) in CUBES.items():
        eid = uid()
        faces = {f: {"uv": [0, 0, 1, 1], "texture": 0} for f in ["north", "south", "east", "west", "up", "down"]}
        elements.append({"name": name.split("_", 1)[1], "box_uv": False, "rescale": False, "locked": False,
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
            animators[ids[bone]] = {"name": bone, "type": "bone", "keyframes": kfs}
        animations.append({
            "uuid": uid(), "name": aname, "loop": spec["loop"], "override": False, "length": spec["length"],
            "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "",
            "loop_delay": "", "animators": animators,
        })

    return {
        "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
        "name": "mcroyale_gunner", "model_identifier": "mcroyale_gunner", "visible_box": [1, 2, 0],
        "variable_placeholders": "", "variable_placeholder_buttons": [], "timeline_setups": [],
        "unhandled_root_fields": {}, "resolution": {"width": 16, "height": 16},
        "elements": elements, "outliner": [nodes["root"]], "animations": animations,
        "textures": [{
            "path": "", "name": "blank.png", "folder": "", "namespace": "", "id": "0", "width": 1, "height": 1,
            "uv_width": 1, "uv_height": 1, "particle": False, "use_as_default": False, "layers_enabled": False,
            "sync_to_project": "", "render_mode": "default", "render_sides": "auto", "frame_time": 1,
            "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False, "visible": True,
            "internal": True, "saved": True, "uuid": uid(), "source": BLANK_PNG,
        }],
    }


def main(repo):
    data = json.dumps(build(), ensure_ascii=False, indent=1)
    for path in [os.path.join(repo, "assets", "models", "modelengine", "mcroyale_gunner.bbmodel"),
                 os.path.join(repo, "src", "main", "resources", "modelengine", "mcroyale_gunner.bbmodel")]:
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(data)
        print("wrote", path)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), ".."))

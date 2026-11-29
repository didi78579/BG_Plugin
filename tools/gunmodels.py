"""
총기 3D 모델 / 텍스처 / 아이콘 / 리소스팩 / Blockbench(.bbmodel) 생성기.

모델 좌표계 (마인크래프트 Java 모델과 동일, 16 = 1블록)
  x: 총의 좌우 폭 (가운데 8)
  y: 위
  z: 길이. 총구가 z가 작은 쪽(north), 손잡이 뒤쪽이 z가 큰 쪽(south)

부품(bone)을 나눠 두어서 Blockbench / ModelEngine 에서 장전, 사격 모션을 만들 수 있다.
  root
   ├ frame     : 프레임, 손잡이, 방아쇠울
   ├ slide     : 슬라이드 (사격/장전 시 뒤로 젖혀짐), 가늠자/가늠쇠
   ├ barrel    : 총열
   ├ magazine  : 탄창 (장전 시 빠짐)
   ├ trigger   : 방아쇠
   └ hammer    : 공이치기 (M1911, Desert Eagle)
"""
from __future__ import annotations

import base64
import io
import json
import math
import os
import random
import sys
import uuid
from dataclasses import dataclass, field

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

PX = 4  # 텍스처 해상도: 모델 1단위당 4px

# ───────────────────────── 데이터 구조 ─────────────────────────


@dataclass
class Box:
    name: str
    bone: str
    frm: tuple
    to: tuple
    mat: str
    rot: tuple | None = None  # (axis, angle, origin)
    decals: dict = field(default_factory=dict)  # face -> [decal names]


@dataclass
class Gun:
    id: str
    name: str
    boxes: list
    bone_pivots: dict
    materials: dict
    display: dict


def hexrgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


# ───────────────────────── 총 정의 ─────────────────────────

GRIP_ROT = -22.5


def glock17() -> Gun:
    g = ("x", GRIP_ROT, (8, 8, 10.5))
    boxes = [
        Box("slide", "slide", (7, 9, 2), (9, 11, 12), "slide",
            decals={"east": ["serration"], "west": ["serration"], "up": ["port"], "north": ["muzzle_cut"]}),
        Box("front_sight", "slide", (7.8, 11, 2.4), (8.2, 11.4, 3), "sight"),
        Box("rear_sight", "slide", (7.4, 11, 11), (8.6, 11.5, 11.6), "sight"),
        Box("barrel", "barrel", (7.55, 9.55, 1.8), (8.45, 10.45, 9), "barrel", decals={"north": ["bore"]}),
        Box("dust_cover", "frame", (7.1, 8, 2.6), (8.9, 9, 12), "polymer", decals={"east": ["rail"], "west": ["rail"]}),
        Box("grip", "frame", (7.05, 2.9, 9), (8.95, 8.2, 12.3), "polymer", g,
            decals={"east": ["stipple"], "west": ["stipple"], "south": ["stipple"]}),
        Box("guard_front", "frame", (7.5, 6.9, 5.8), (8.5, 8, 6.4), "polymer"),
        Box("guard_bottom", "frame", (7.5, 6.5, 5.8), (8.5, 6.9, 9.4), "polymer"),
        Box("trigger", "trigger", (7.75, 7.1, 7.4), (8.25, 8, 7.9), "trigger"),
        Box("magazine", "magazine", (7.3, 2.7, 9.3), (8.7, 8, 12), "mag", g),
        Box("mag_base", "magazine", (7.15, 2.35, 9.15), (8.85, 2.9, 12.2), "polymer", g),
    ]
    return Gun("glock17", "Glock 17", boxes,
               bone_pivots={"root": (8, 8, 10), "frame": (8, 8, 10), "slide": (8, 10, 12), "barrel": (8, 10, 8),
                            "magazine": (8, 5, 10.6), "trigger": (8, 8, 7.6)},
               materials={"slide": "#34363b", "sight": "#1d1e21", "barrel": "#4a4d52", "polymer": "#26272a",
                          "trigger": "#1b1c1e", "mag": "#2f3033"},
               display=default_display())


def m1911() -> Gun:
    g = ("x", GRIP_ROT, (8, 8, 10.6))
    boxes = [
        Box("slide", "slide", (7.05, 9, 1.8), (8.95, 10.9, 12), "steel",
            decals={"east": ["serration"], "west": ["serration"], "up": ["port"], "north": ["muzzle_cut"]}),
        Box("front_sight", "slide", (7.8, 10.9, 2.2), (8.2, 11.3, 2.8), "dark"),
        Box("rear_sight", "slide", (7.4, 10.9, 11.1), (8.6, 11.4, 11.7), "dark"),
        Box("bushing", "barrel", (7.4, 9.2, 1.6), (8.6, 10.5, 1.8), "steel_light", decals={"north": ["bore"]}),
        Box("barrel", "barrel", (7.6, 9.4, 1.8), (8.4, 10.3, 9), "steel_light"),
        Box("frame", "frame", (7.1, 8, 3.4), (8.9, 9, 12.1), "steel"),
        Box("grip_frame", "frame", (7.1, 2.9, 9.3), (8.9, 8.2, 12.1), "steel", g),
        Box("grip_panels", "frame", (6.9, 3.5, 9.5), (9.1, 7.7, 11.8), "wood", g,
            decals={"east": ["wood", "checker"], "west": ["wood", "checker"]}),
        Box("beavertail", "frame", (7.3, 8.1, 12), (8.7, 8.6, 13), "steel"),
        Box("guard_front", "frame", (7.5, 6.9, 5.9), (8.5, 8, 6.5), "steel"),
        Box("guard_bottom", "frame", (7.5, 6.5, 5.9), (8.5, 6.9, 9.5), "steel"),
        Box("slide_stop", "frame", (8.9, 8.6, 7.2), (9.1, 9.1, 8.6), "dark"),
        Box("trigger", "trigger", (7.7, 7.1, 7.5), (8.3, 8, 8.1), "dark"),
        Box("hammer", "hammer", (7.6, 9.2, 12), (8.4, 10.7, 12.6), "dark"),
        Box("magazine", "magazine", (7.3, 2.7, 9.5), (8.7, 8, 11.9), "mag", g),
        Box("mag_base", "magazine", (7.2, 2.4, 9.4), (8.8, 2.9, 12), "dark", g),
    ]
    return Gun("m1911", "M1911", boxes,
               bone_pivots={"root": (8, 8, 10), "frame": (8, 8, 10), "slide": (8, 10, 12), "barrel": (8, 10, 8),
                            "magazine": (8, 5, 10.6), "trigger": (8, 8, 7.7), "hammer": (8, 9.3, 12.3)},
               materials={"steel": "#3c4048", "steel_light": "#5b6068", "dark": "#222429", "wood": "#7a4a2b",
                          "mag": "#2e3036"},
               display=default_display())


def desert_eagle() -> Gun:
    g = ("x", GRIP_ROT, (8, 8, 11))
    boxes = [
        Box("barrel", "barrel", (7.05, 10.2, 0.8), (8.95, 11.9, 10), "silver",
            decals={"north": ["bore"], "east": ["flute"], "west": ["flute"]}),
        Box("top_rail", "barrel", (7.5, 11.9, 1.4), (8.5, 12.2, 9.4), "dark", decals={"up": ["rail_top"]}),
        Box("slide", "slide", (7, 8.9, 3), (9, 10.2, 13.2), "silver"),
        Box("slide_rear", "slide", (7, 10.2, 10), (9, 11.7, 13.2), "silver",
            decals={"east": ["serration"], "west": ["serration"]}),
        Box("front_sight", "barrel", (7.8, 12.2, 1.6), (8.2, 12.6, 2.2), "dark"),
        Box("rear_sight", "slide", (7.4, 11.7, 12.3), (8.6, 12.2, 12.9), "dark"),
        Box("frame", "frame", (7.1, 8, 3.6), (8.9, 8.9, 12.8), "silver"),
        Box("grip", "frame", (7, 2.5, 9.7), (9, 8.2, 13), "rubber", g,
            decals={"east": ["stipple"], "west": ["stipple"], "south": ["stipple"]}),
        Box("guard_front", "frame", (7.5, 6.8, 5.6), (8.5, 8, 6.3), "silver"),
        Box("guard_bottom", "frame", (7.5, 6.4, 5.6), (8.5, 6.8, 9.9), "silver"),
        Box("trigger", "trigger", (7.7, 7, 7.8), (8.3, 8, 8.4), "dark"),
        Box("hammer", "hammer", (7.6, 9.6, 13.1), (8.4, 11.2, 13.7), "dark"),
        Box("magazine", "magazine", (7.3, 2.3, 10), (8.7, 8, 12.7), "mag", g),
        Box("mag_base", "magazine", (7.2, 2.0, 9.9), (8.8, 2.6, 12.8), "dark", g),
    ]
    return Gun("desert_eagle", "Desert Eagle", boxes,
               bone_pivots={"root": (8, 8, 10), "frame": (8, 8, 10), "slide": (8, 10, 13), "barrel": (8, 11, 5),
                            "magazine": (8, 5, 11.3), "trigger": (8, 8, 8), "hammer": (8, 9.7, 13.4)},
               materials={"silver": "#a3a8ae", "dark": "#26282c", "rubber": "#1f2023", "mag": "#55585e"},
               display=default_display())


def default_display():
    # 손에 들었을 때 위치. Blockbench 의 Display 탭에서 미세 조정 가능
    # 총은 장전된 쇠뇌(CROSSBOW)로 만들어지는데, 게임이 1인칭에서 장전된 쇠뇌를
    # 화면 가운데로 옮기고 y축으로 10도 돌려서 그린다 → y -10 으로 되돌림.
    # 3인칭은 총구가 앞, 손잡이가 아래로 오도록 회전 없음 (게임 화면으로 확인한 값).
    return {
        "firstperson_righthand": {"rotation": [0, -10, 0], "translation": [3, 2.5, -2], "scale": [0.9, 0.9, 0.9]},
        "firstperson_lefthand": {"rotation": [0, 10, 0], "translation": [-3, 2.5, -2], "scale": [0.9, 0.9, 0.9]},
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 1.5, -2.5], "scale": [0.65, 0.65, 0.65]},
        "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 1.5, -2.5], "scale": [0.65, 0.65, 0.65]},
        "head": {"rotation": [0, 90, 0], "translation": [0, 6, 0], "scale": [1, 1, 1]},
    }


GUNS = [glock17, m1911, desert_eagle]

# ───────────────────────── 면 / UV ─────────────────────────

FACES = ["north", "south", "east", "west", "up", "down"]
SHADE = {"up": 1.18, "north": 0.88, "south": 0.9, "east": 1.0, "west": 0.94, "down": 0.68}


def face_dims(b: Box, face):
    dx, dy, dz = (b.to[i] - b.frm[i] for i in range(3))
    return {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy),
            "up": (dx, dz), "down": (dx, dz)}[face]


def pack_uv(gun: Gun, size):
    """단순 선반 배치. face -> (x, y, w, h) 픽셀"""
    rects = []
    for bi, b in enumerate(gun.boxes):
        for f in FACES:
            w, h = face_dims(b, f)
            rects.append((bi, f, max(1, math.ceil(w * PX - 1e-6)), max(1, math.ceil(h * PX - 1e-6))))
    rects.sort(key=lambda r: -r[3])
    out = {}
    x = y = row_h = 0
    for bi, f, w, h in rects:
        if x + w > size:
            x, y, row_h = 0, y + row_h, 0
        if y + h > size:
            return None
        out[(bi, f)] = (x, y, w, h)
        x += w
        row_h = max(row_h, h)
    return out


# ───────────────────────── 텍스처 ─────────────────────────


def paint_texture(gun: Gun, layout, size, seed):
    rnd = random.Random(seed)
    img = np.zeros((size, size, 4), dtype=np.float32)
    for (bi, f), (x, y, w, h) in layout.items():
        b = gun.boxes[bi]
        base = np.array(hexrgb(gun.materials[b.mat]), dtype=np.float32) * SHADE[f]
        region = np.tile(base, (h, w, 1))
        # 살짝의 질감 노이즈
        noise = np.array([[rnd.uniform(-5, 5) for _ in range(w)] for _ in range(h)], dtype=np.float32)
        region += noise[..., None]
        fw, fh = face_dims(b, f)
        for d in b.decals.get(f, []):
            apply_decal(region, d, f, b, rnd)
        # 테두리를 어둡게 해서 부품 경계가 보이게
        if w > 2 and h > 2:
            edge = 0.72
            region[0, :, :] *= edge if f != "up" else 1.12
            region[-1, :, :] *= edge
            region[:, 0, :] *= edge
            region[:, -1, :] *= edge
        img[y:y + h, x:x + w, :3] = region
        img[y:y + h, x:x + w, 3] = 255
    img[..., :3] = np.clip(img[..., :3], 0, 255)
    return Image.fromarray(img.astype(np.uint8), "RGBA")


def u_toward_rear(face):
    """east 면은 u 가 -z 쪽으로(총구 쪽) 증가, west 면은 +z 쪽(뒤쪽)으로 증가"""
    return face == "west"


def apply_decal(r, name, face, b: Box, rnd):
    h, w, _ = r.shape
    if name == "serration":
        # 슬라이드 뒤쪽 세로 홈
        n = min(w, int(2.4 * PX))
        cols = range(w - n, w) if u_toward_rear(face) else range(0, n)
        for i, c in enumerate(cols):
            if i % 2 == 0:
                r[1:h - 1, c, :] *= 0.55
    elif name == "port":
        # 탄피 배출구 (윗면 오른쪽 절반, 가운데쯤)
        x0, x1 = int(w * 0.5), w - 1
        z0, z1 = int(h * 0.3), int(h * 0.55)
        r[z0:z1, x0:x1, :] = np.array([18, 18, 20], dtype=np.float32)
        r[z0:z1, x0, :] = np.array([90, 92, 96], dtype=np.float32)
    elif name == "bore":
        cx, cy = w / 2, h / 2
        rad = min(w, h) * 0.28
        for yy in range(h):
            for xx in range(w):
                if (xx + 0.5 - cx) ** 2 + (yy + 0.5 - cy) ** 2 <= rad * rad:
                    r[yy, xx, :] = np.array([8, 8, 9], dtype=np.float32)
    elif name == "muzzle_cut":
        r[:, :, :] *= 0.92
    elif name == "rail":
        r[: max(1, h // 3), :, :] *= 0.8
        for c in range(0, w, 3):
            r[: max(1, h // 3), c, :] *= 0.7
    elif name == "rail_top":
        for row in range(0, h, 3):
            r[row, :, :] *= 0.6
    elif name == "flute":
        mid = h // 2
        r[mid - 1:mid + 1, 2:w - 2, :] *= 0.75
    elif name == "stipple":
        for yy in range(1, h - 1):
            for xx in range(1, w - 1):
                if (xx + yy * 3) % 4 == 0 or rnd.random() < 0.15:
                    r[yy, xx, :] *= 0.7
    elif name == "wood":
        for yy in range(h):
            for xx in range(w):
                streak = math.sin((xx * 0.9 + math.sin(yy * 0.35) * 3) * 0.9)
                r[yy, xx, :] *= 1.0 + streak * 0.08
    elif name == "checker":
        for yy in range(2, h - 2):
            for xx in range(2, w - 2):
                if (xx + yy) % 3 == 0 or (xx - yy) % 3 == 0:
                    r[yy, xx, :] *= 0.82


# ───────────────────────── 기하 ─────────────────────────


def rot_matrix(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def face_quad(b: Box, face):
    """면의 네 꼭짓점 (u0v0, u1v0, u1v1, u0v1 순서; v0 = 텍스처 위쪽)"""
    x1, y1, z1 = b.frm
    x2, y2, z2 = b.to
    q = {
        "north": [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)],
        "south": [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)],
        "east": [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)],
        "west": [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)],
        "up": [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)],
        "down": [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)],
    }[face]
    pts = np.array(q, dtype=np.float64)
    if b.rot:
        axis, ang, origin = b.rot
        o = np.array(origin, dtype=np.float64)
        pts = (pts - o) @ rot_matrix(axis, ang).T + o
    return pts


# ───────────────────────── 렌더러 (아이콘 / 미리보기) ─────────────────────────


def render(gun: Gun, tex: Image.Image, layout, view, width, height, scale, center):
    """아주 단순한 소프트웨어 래스터라이저 (z버퍼, 텍스처 샘플링)"""
    texa = np.asarray(tex).astype(np.float32)
    color = np.zeros((height, width, 4), dtype=np.float32)
    zbuf = np.full((height, width), np.inf)
    R = view
    c = np.array(center)
    for bi, b in enumerate(gun.boxes):
        for f in FACES:
            quad = face_quad(b, f)
            cam = (quad - c) @ R.T
            # 뒷면 제거: 카메라는 -z 를 바라봄 → 법선의 z 가 양수여야 보임
            # 꼭짓점 순서상 이 외적은 면의 안쪽을 향하므로 부호를 뒤집는다
            n = -np.cross(cam[1] - cam[0], cam[3] - cam[0])
            if n[2] <= 1e-9:
                continue
            sx = cam[:, 0] * scale + width / 2
            sy = -cam[:, 1] * scale + height / 2
            depth = -cam[:, 2]
            ux, uy, uw, uh = layout[(bi, f)]
            uv = np.array([[ux, uy], [ux + uw, uy], [ux + uw, uy + uh], [ux, uy + uh]], dtype=np.float64)
            light = max(0.55, min(1.15, 0.75 + 0.4 * (n[1] / (np.linalg.norm(n) + 1e-9)) + 0.15))
            for tri in ((0, 1, 2), (0, 2, 3)):
                raster_tri(color, zbuf, texa, sx[list(tri)], sy[list(tri)], depth[list(tri)], uv[list(tri)], light)
    return Image.fromarray(np.clip(color, 0, 255).astype(np.uint8), "RGBA")


def raster_tri(color, zbuf, tex, xs, ys, zs, uvs, light):
    h, w = zbuf.shape
    minx, maxx = max(int(math.floor(xs.min())), 0), min(int(math.ceil(xs.max())), w - 1)
    miny, maxy = max(int(math.floor(ys.min())), 0), min(int(math.ceil(ys.max())), h - 1)
    if minx > maxx or miny > maxy:
        return
    gx, gy = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
    x0, x1, x2 = xs
    y0, y1, y2 = ys
    den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
    if abs(den) < 1e-12:
        return
    a = ((y1 - y2) * (gx - x2) + (x2 - x1) * (gy - y2)) / den
    bb = ((y2 - y0) * (gx - x2) + (x0 - x2) * (gy - y2)) / den
    cc = 1 - a - bb
    inside = (a >= -1e-6) & (bb >= -1e-6) & (cc >= -1e-6)
    if not inside.any():
        return
    z = a * zs[0] + bb * zs[1] + cc * zs[2]
    u = a * uvs[0, 0] + bb * uvs[1, 0] + cc * uvs[2, 0]
    v = a * uvs[0, 1] + bb * uvs[1, 1] + cc * uvs[2, 1]
    sub_z = zbuf[miny:maxy + 1, minx:maxx + 1]
    mask = inside & (z < sub_z)
    if not mask.any():
        return
    ui = np.clip(u.astype(int), 0, tex.shape[1] - 1)
    vi = np.clip(v.astype(int), 0, tex.shape[0] - 1)
    sample = tex[vi, ui]
    sub_c = color[miny:maxy + 1, minx:maxx + 1]
    lit = sample.copy()
    lit[..., :3] *= light
    sub_c[mask] = lit[mask]
    sub_z[mask] = z[mask]


def view_matrix(yaw, pitch):
    """yaw: y축 회전, pitch: x축 회전 (도). 반환값은 월드→카메라 회전"""
    return rot_matrix("x", pitch) @ rot_matrix("y", yaw)


def bounds(gun):
    pts = np.concatenate([face_quad(b, f) for b in gun.boxes for f in FACES])
    return pts.min(0), pts.max(0)


def make_icon(gun, tex, layout, size=32):
    lo, hi = bounds(gun)
    center = (lo + hi) / 2
    # 오른쪽(+x)에서 본 옆모습 → 총구가 화면 오른쪽
    R = view_matrix(90, 0)
    big = size * 8
    span = max(hi[2] - lo[2], hi[1] - lo[1])
    scale = big * 0.9 / span
    img = render(gun, tex, layout, R, big, big, scale, center)
    small = img.resize((size, size), Image.LANCZOS)
    arr = np.asarray(small).astype(np.float32)
    alpha = arr[..., 3] > 110
    out = np.zeros_like(arr)
    out[alpha] = arr[alpha]
    out[alpha, 3] = 255
    # 1px 외곽선
    pad = np.pad(alpha, 1)
    neigh = pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]
    outline = neigh & ~alpha
    out[outline] = np.array([14, 14, 16, 255], dtype=np.float32)
    # 위쪽 가장자리 하이라이트
    top = alpha & ~np.pad(alpha, ((1, 0), (0, 0)))[:-1]
    out[top, :3] = np.clip(out[top, :3] * 1.25 + 10, 0, 255)
    # 총구가 오른쪽을 향하도록 좌우 반전
    return Image.fromarray(out.astype(np.uint8), "RGBA").transpose(Image.FLIP_LEFT_RIGHT)


def make_preview(gun, tex, layout, w=720, h=480):
    lo, hi = bounds(gun)
    center = (lo + hi) / 2
    R = view_matrix(55, 22)
    span = max(hi - lo)
    img = render(gun, tex, layout, R, w * 2, h * 2, (w * 2) * 0.62 / span, center)
    img = img.resize((w, h), Image.LANCZOS)
    bg = Image.new("RGBA", (w, h), (232, 234, 238, 255))
    bg.alpha_composite(img)
    return bg


# ───────────────────────── 출력: 리소스팩 ─────────────────────────


def uv16(rect, size):
    x, y, w, h = rect
    k = 16.0 / size
    return [round(x * k, 4), round(y * k, 4), round((x + w) * k, 4), round((y + h) * k, 4)]


# 1인칭 자세(포즈) 변형. 리소스팩이 키 입력을 보고 바로 바꿔 끼우므로 서버 지연이 없다.
#   hip      : 기본 (허리 사격)
#   hip_fire : 좌클릭(사격) 중 → 총이 살짝 들리고 슬라이드가 뒤로
#   ads      : 우클릭(조준) 중 → 화면 가운데로 끌어와 가늠자 정렬
#   ads_fire : 조준 + 사격
SLIDE_BACK = 1.4


def pose_display(base, pose):
    d = json.loads(json.dumps(base))
    fp = d["firstperson_righthand"]
    if pose in ("ads", "ads_fire"):
        fp["rotation"] = [0, -10, 0]
        fp["translation"] = [1.3, 4.6, 1.5]
        fp["scale"] = [0.9, 0.9, 0.9]
    if pose in ("hip_fire", "ads_fire"):
        fp["rotation"] = [fp["rotation"][0] + 7, fp["rotation"][1], fp["rotation"][2]]
        t = fp["translation"]
        fp["translation"] = [round(t[0], 2), round(t[1] + 0.3, 2), round(t[2] + 1.2, 2)]
    lp = d["firstperson_lefthand"]
    lp["rotation"] = [fp["rotation"][0], -fp["rotation"][1], fp["rotation"][2]]
    lp["translation"] = [-fp["translation"][0], fp["translation"][1], fp["translation"][2]]
    lp["scale"] = fp["scale"]
    return d


def java_model(gun, layout, size, pose="hip"):
    elements = []
    firing = pose.endswith("_fire")
    for bi, b in enumerate(gun.boxes):
        frm, to = list(b.frm), list(b.to)
        if firing and b.bone == "slide":
            frm[2] += SLIDE_BACK
            to[2] += SLIDE_BACK
        el = {"name": b.name, "from": frm, "to": to, "faces": {}}
        if b.rot:
            axis, ang, origin = b.rot
            el["rotation"] = {"angle": ang, "axis": axis, "origin": list(origin)}
        for f in FACES:
            el["faces"][f] = {"uv": uv16(layout[(bi, f)], size), "texture": "#0"}
        elements.append(el)
    return {
        "textures": {"0": f"mcroyale:item/{gun.id}", "particle": f"mcroyale:item/{gun.id}"},
        "elements": elements,
        "display": pose_display(gun.display, pose),
    }


POSES = ["hip", "hip_fire", "ads", "ads_fire"]


def model_name(gun, pose):
    return f"mcroyale:item/{gun.id}" if pose == "hip" else f"mcroyale:item/{gun.id}_{pose}"


def item_definition(gun):
    """
    인벤토리/바닥/액자: 2D 아이콘
    1인칭: 우클릭(key.use) / 좌클릭(key.attack) 을 누르고 있는지에 따라 조준, 사격 자세로 바꿈
    3인칭: 기본 자세 (키 입력은 보는 사람의 키라서 3인칭에는 쓰지 않음)
    """
    def m(pose):
        return {"type": "minecraft:model", "model": model_name(gun, pose)}

    def key(bind, on_true, on_false):
        return {"type": "minecraft:condition", "property": "minecraft:keybind_down", "keybind": bind,
                "on_true": on_true, "on_false": on_false}

    first_person = key("key.use",
                       key("key.attack", m("ads_fire"), m("ads")),
                       key("key.attack", m("hip_fire"), m("hip")))
    return {
        "model": {
            "type": "minecraft:select",
            "property": "minecraft:display_context",
            "cases": [
                {"when": ["gui", "ground", "fixed"],
                 "model": {"type": "minecraft:model", "model": f"mcroyale:item/{gun.id}_icon"}},
                {"when": ["firstperson_righthand", "firstperson_lefthand"], "model": first_person},
            ],
            "fallback": m("hip"),
        }
    }


# ───────────────────────── 출력: Blockbench (.bbmodel) ─────────────────────────


def bb_uuid():
    return str(uuid.uuid4())


def bbmodel(gun, layout, size, tex_png: bytes, anims: dict):
    elements = []
    bone_children = {}
    for bi, b in enumerate(gun.boxes):
        eid = bb_uuid()
        faces = {}
        for f in FACES:
            x, y, w, h = layout[(bi, f)]
            faces[f] = {"uv": [x, y, x + w, y + h], "texture": 0}
        el = {
            "name": b.name, "box_uv": False, "rescale": False, "locked": False,
            "from": list(b.frm), "to": list(b.to), "autouv": 0, "color": bi % 8,
            "origin": list(b.rot[2]) if b.rot else list(b.frm), "faces": faces,
            "type": "cube", "uuid": eid,
        }
        if b.rot:
            r = [0, 0, 0]
            r["xyz".index(b.rot[0])] = b.rot[1]
            el["rotation"] = r
        elements.append(el)
        bone_children.setdefault(b.bone, []).append(eid)

    bone_uuid = {name: bb_uuid() for name in list(bone_children) + ["root"]}
    children = []
    for name in ["frame", "slide", "barrel", "magazine", "trigger", "hammer"]:
        if name not in bone_children:
            continue
        children.append({
            "name": name, "origin": list(gun.bone_pivots.get(name, (8, 8, 8))), "rotation": [0, 0, 0],
            "color": 0, "uuid": bone_uuid[name], "export": True, "isOpen": True, "locked": False,
            "visibility": True, "autouv": 0, "children": bone_children[name],
        })
    outliner = [{
        "name": "root", "origin": list(gun.bone_pivots["root"]), "rotation": [0, 0, 0], "color": 0,
        "uuid": bone_uuid["root"], "export": True, "isOpen": True, "locked": False, "visibility": True,
        "autouv": 0, "children": children,
    }]

    animations = []
    for aname, spec in anims.items():
        animators = {}
        for bone, channels in spec["bones"].items():
            if bone not in bone_uuid:
                continue
            kfs = []
            for channel, frames in channels.items():
                for t, vec in frames:
                    kfs.append({
                        "channel": channel,
                        "data_points": [{"x": vec[0], "y": vec[1], "z": vec[2]}],
                        "uuid": bb_uuid(), "time": t, "color": -1, "interpolation": "linear",
                    })
            animators[bone_uuid[bone]] = {"name": bone, "type": "bone", "keyframes": kfs}
        animations.append({
            "uuid": bb_uuid(), "name": aname, "loop": "once", "override": False,
            "length": spec["length"], "snapping": 20, "selected": False, "anim_time_update": "",
            "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animators,
        })

    return {
        "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
        "name": gun.id,
        "model_identifier": gun.id,
        "visible_box": [1, 1, 0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": size, "height": size},
        "elements": elements,
        "outliner": outliner,
        "textures": [{
            "path": "", "name": f"{gun.id}.png", "folder": "", "namespace": "", "id": "0",
            "width": size, "height": size, "uv_width": size, "uv_height": size,
            "particle": False, "use_as_default": False, "layers_enabled": False, "sync_to_project": "",
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True,
            "saved": True, "uuid": bb_uuid(),
            "source": "data:image/png;base64," + base64.b64encode(tex_png).decode(),
        }],
        "animations": animations,
    }


def pistol_animations(has_hammer: bool, mag_drop=7.0, slide_back=1.6):
    """사격 / 장전 / 빈 탄창 장전 예시 모션. Blockbench 에서 열어 고칠 수 있다"""
    shoot = {
        "length": 0.2,
        "bones": {
            "slide": {"position": [(0, (0, 0, 0)), (0.05, (0, 0, slide_back)), (0.15, (0, 0, 0))]},
            "barrel": {"position": [(0, (0, 0, 0)), (0.05, (0, 0, slide_back * 0.3)), (0.15, (0, 0, 0))]},
            "trigger": {"rotation": [(0, (0, 0, 0)), (0.03, (-12, 0, 0)), (0.12, (0, 0, 0))]},
            "root": {"rotation": [(0, (0, 0, 0)), (0.04, (6, 0, 0)), (0.2, (0, 0, 0))]},
        },
    }
    if has_hammer:
        shoot["bones"]["hammer"] = {"rotation": [(0, (0, 0, 0)), (0.03, (40, 0, 0)), (0.1, (0, 0, 0))]}
    reload = {
        "length": 1.6,
        "bones": {
            "root": {"rotation": [(0, (0, 0, 0)), (0.2, (-10, 0, 15)), (1.3, (-10, 0, 15)), (1.6, (0, 0, 0))]},
            "magazine": {"position": [(0, (0, 0, 0)), (0.15, (0, 0, 0)), (0.4, (0, -mag_drop, 2)),
                                      (0.8, (0, -mag_drop, 2)), (1.1, (0, 0, 0))]},
        },
    }
    reload_empty = {
        "length": 2.0,
        "bones": {
            "root": {"rotation": [(0, (0, 0, 0)), (0.2, (-10, 0, 15)), (1.7, (-10, 0, 15)), (2.0, (0, 0, 0))]},
            "magazine": {"position": [(0, (0, 0, 0)), (0.15, (0, 0, 0)), (0.4, (0, -mag_drop, 2)),
                                      (0.8, (0, -mag_drop, 2)), (1.1, (0, 0, 0))]},
            # 빈 탄창이면 슬라이드가 뒤로 젖혀진 채로 시작해서 마지막에 놓인다
            "slide": {"position": [(0, (0, 0, slide_back)), (1.35, (0, 0, slide_back)), (1.45, (0, 0, 0))]},
        },
    }
    return {"shoot": shoot, "reload": reload, "reload_empty": reload_empty}


# ───────────────────────── 메인 ─────────────────────────


def main(out_root):
    pack = os.path.join(out_root, "resourcepack")
    models_dir = os.path.join(pack, "assets", "mcroyale", "models", "item")
    tex_dir = os.path.join(pack, "assets", "mcroyale", "textures", "item")
    items_dir = os.path.join(pack, "assets", "mcroyale", "items")
    bb_dir = os.path.join(out_root, "models", "modelengine")
    art_dir = os.path.join(out_root, "art")
    for d in (models_dir, tex_dir, items_dir, bb_dir, art_dir):
        os.makedirs(d, exist_ok=True)

    with open(os.path.join(pack, "pack.mcmeta"), "w", encoding="utf-8") as f:
        json.dump({"pack": {"description": "McRoyale 총기 리소스팩", "min_format": 97, "max_format": 97}},
                  f, ensure_ascii=False, indent=2)

    previews = []
    for maker in GUNS:
        gun = maker()
        size = 64
        layout = pack_uv(gun, size)
        while layout is None:
            size *= 2
            layout = pack_uv(gun, size)
        tex = paint_texture(gun, layout, size, seed=gun.id)
        buf = io.BytesIO()
        tex.save(buf, "PNG")
        tex.save(os.path.join(tex_dir, f"{gun.id}.png"))

        icon = make_icon(gun, tex, layout, 32)
        icon.save(os.path.join(tex_dir, f"{gun.id}_icon.png"))
        icon.resize((256, 256), Image.NEAREST).save(os.path.join(art_dir, f"{gun.id}_icon_x8.png"))

        with open(os.path.join(models_dir, f"{gun.id}.json"), "w", encoding="utf-8") as f:
            json.dump(java_model(gun, layout, size), f, indent=2)
        for pose in POSES[1:]:
            with open(os.path.join(models_dir, f"{gun.id}_{pose}.json"), "w", encoding="utf-8") as f:
                json.dump(java_model(gun, layout, size, pose), f, indent=2)
        with open(os.path.join(models_dir, f"{gun.id}_icon.json"), "w", encoding="utf-8") as f:
            json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"mcroyale:item/{gun.id}_icon"}},
                      f, indent=2)
        with open(os.path.join(items_dir, f"{gun.id}.json"), "w", encoding="utf-8") as f:
            json.dump(item_definition(gun), f, indent=2)

        has_hammer = any(b.bone == "hammer" for b in gun.boxes)
        with open(os.path.join(bb_dir, f"{gun.id}.bbmodel"), "w", encoding="utf-8") as f:
            json.dump(bbmodel(gun, layout, size, buf.getvalue(), pistol_animations(has_hammer)), f)

        prev = make_preview(gun, tex, layout)
        prev.save(os.path.join(art_dir, f"{gun.id}_preview.png"))
        previews.append((gun, prev, icon))
        print(f"{gun.id}: 부품 {len(gun.boxes)}개, 텍스처 {size}x{size}")

    # 한 장에 모아 보기
    w, h = 720, 480
    sheet = Image.new("RGBA", (w * len(previews), h + 300), (232, 234, 238, 255))
    d = ImageDraw.Draw(sheet)
    for i, (gun, prev, icon) in enumerate(previews):
        sheet.alpha_composite(prev, (i * w, 0))
        big = icon.resize((256, 256), Image.NEAREST)
        sheet.alpha_composite(big, (i * w + (w - 256) // 2, h + 20))
        d.text((i * w + 20, 16), gun.name, fill=(30, 30, 34, 255))
    sheet.save(os.path.join(art_dir, "pistols_sheet.png"))
    zip_pack(pack, os.path.join(out_root, "..", "dist", "McRoyale-pack.zip"))


def zip_pack(pack_dir, zip_path):
    """서버에서 내려줄 리소스팩 zip. 파일 순서와 시간을 고정해서 내용이 같으면 SHA-1 도 같게"""
    import hashlib
    import zipfile
    os.makedirs(os.path.dirname(zip_path), exist_ok=True)
    files = []
    for root, _, names in os.walk(pack_dir):
        for n in names:
            full = os.path.join(root, n)
            files.append((os.path.relpath(full, pack_dir).replace(os.sep, "/"), full))
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
        for rel, full in sorted(files):
            info = zipfile.ZipInfo(rel, date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            with open(full, "rb") as f:
                z.writestr(info, f.read())
    with open(zip_path, "rb") as f:
        sha1 = hashlib.sha1(f.read()).hexdigest()
    with open(zip_path + ".sha1", "w") as f:
        f.write(sha1 + "\n")
    print("리소스팩:", zip_path, "sha1", sha1)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else ".")

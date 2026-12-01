#!/usr/bin/env python3
"""Sinh texture cho resource pack: vòng chọn (6 ô, mỗi ảnh tô sáng 1 ô), overlay màn hình và texture gậy.
Chạy: python3 generate_assets.py   (cần Pillow). Thay bằng nghệ thuật của bạn khi có."""
import math, os
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(__file__), "assets/godwand/textures")
S, SS = 256, 4            # kích thước cuối / siêu mẫu
N = 7
COLORS = [(102,224,255),(201,179,138),(255,138,61),(157,123,255),(255,79,184),(192,76,255),(124,255,158)]

def pt(cx, cy, r, ang):   # ang: 0 = đỉnh, theo chiều kim đồng hồ
    return (cx + r*math.sin(ang), cy - r*math.cos(ang))

def segment(d, cx, cy, r0, r1, a0, a1, fill, outline=None, w=0):
    pts = []
    steps = 40
    for i in range(steps+1):
        pts.append(pt(cx, cy, r1, a0 + (a1-a0)*i/steps))
    for i in range(steps, -1, -1):
        pts.append(pt(cx, cy, r0, a0 + (a1-a0)*i/steps))
    d.polygon(pts, fill=fill)
    if outline: d.line(pts + [pts[0]], fill=outline, width=w)

def icon(d, k, cx, cy, sz, col):
    c = col + (255,)
    if k == 0:   # Spatial Path: 3 chevron
        for i in range(3):
            o = (i-1)*sz*0.55
            d.line([(cx-sz*.5+o, cy-sz*.5), (cx+o, cy), (cx-sz*.5+o, cy+sz*.5)], fill=c, width=int(sz*.16))
    elif k == 1: # Stone Cannon: lục giác
        d.polygon([pt(cx,cy,sz*.7,math.radians(60*i)) for i in range(6)], outline=c, width=int(sz*.16))
        d.ellipse([cx-sz*.18,cy-sz*.18,cx+sz*.18,cy+sz*.18], fill=c)
    elif k == 2: # Earth Drill: mũi khoan
        d.polygon([(cx-sz*.6,cy-sz*.7),(cx+sz*.6,cy-sz*.7),(cx,cy+sz*.8)], outline=c, width=int(sz*.15))
        for i in range(3): d.line([(cx-sz*.4+i*sz*.1,cy-sz*.3+i*sz*.3),(cx+sz*.4-i*sz*.1,cy-sz*.1+i*sz*.3)], fill=c, width=int(sz*.1))
    elif k == 3: # Singularity: vòng đồng tâm
        for r in (.75,.45,.15): d.ellipse([cx-sz*r,cy-sz*r,cx+sz*r,cy+sz*r], outline=c, width=int(sz*.13))
    elif k == 4: # Supernova: tia
        for i in range(8):
            a = math.radians(45*i); d.line([pt(cx,cy,sz*.25,a), pt(cx,cy,sz*.85,a)], fill=c, width=int(sz*.14))
        d.ellipse([cx-sz*.22,cy-sz*.22,cx+sz*.22,cy+sz*.22], fill=c)
    elif k == 6: # Restoration: mũi tên vòng + dấu cộng
        d.arc([cx-sz*.7,cy-sz*.7,cx+sz*.7,cy+sz*.7], 40, 320, fill=c, width=int(sz*.15))
        d.polygon([(cx+sz*.7*math.cos(math.radians(40))-sz*.35, cy+sz*.7*math.sin(math.radians(40))-sz*.2),(cx+sz*.7*math.cos(math.radians(40))+sz*.35, cy+sz*.7*math.sin(math.radians(40))-sz*.2),(cx+sz*.7*math.cos(math.radians(40)), cy+sz*.7*math.sin(math.radians(40))+sz*.3)], fill=c)
        d.line([(cx-sz*.25,cy),(cx+sz*.25,cy)], fill=c, width=int(sz*.12)); d.line([(cx,cy-sz*.25),(cx,cy+sz*.25)], fill=c, width=int(sz*.12))
    else:        # I am Atomic: 3 quỹ đạo
        for i in range(3):
            ex = Image.new("RGBA", (int(sz*2.4),)*2, (0,0,0,0)); e = ImageDraw.Draw(ex); m = sz*1.2
            e.ellipse([m-sz*.95,m-sz*.36,m+sz*.95,m+sz*.36], outline=c, width=int(sz*.1))
            ex = ex.rotate(60*i, resample=Image.BICUBIC)
            d._image.alpha_composite(ex, (int(cx-m), int(cy-m)))
        d.ellipse([cx-sz*.16,cy-sz*.16,cx+sz*.16,cy+sz*.16], fill=c)

def wheel(sel):
    W = S*SS; img = Image.new("RGBA", (W, W), (0,0,0,0)); d = ImageDraw.Draw(img); d._image = img
    cx = cy = W/2; r0, r1 = W*0.22, W*0.48; gap = math.radians(3.2); seg = 2*math.pi/N
    for k in range(N):
        a0 = (k-0.5)*seg + gap; a1 = (k+0.5)*seg - gap
        col = COLORS[k]
        if k == sel:
            segment(d, cx, cy, r0*0.96, r1*1.04, a0, a1, col+(235,), (255,255,255,255), int(W*.008))
        else:
            segment(d, cx, cy, r0, r1, a0, a1, (18,16,30,170), col+(200,), int(W*.004))
        mid = k*seg; ix, iy = pt(cx, cy, (r0+r1)/2, mid)
        icon(d, k, ix, iy, W*0.045, (255,255,255) if k == sel else col)
    d.ellipse([cx-r0*.86, cy-r0*.86, cx+r0*.86, cy+r0*.86], fill=(10,8,20,200), outline=COLORS[sel]+(255,), width=int(W*.006))
    return img.resize((S, S), Image.LANCZOS)

def overlay(alpha):
    return Image.new("RGBA", (16, 16), (255, 255, 255, alpha))

def wand_tex():
    img = Image.new("RGBA", (16, 16), (0,0,0,0)); px = img.load()
    for y in range(5,16):               # thân (cột 0-1)
        for x in range(0,2): px[x,y] = (214,170,60,255) if (x+y)%3 else (160,110,30,255)
    for x in range(3,9):                 # vòng cổ
        for y in range(10,13): px[x,y] = (230,200,90,255) if y==10 else (140,100,30,255)
    for x in range(10,16):               # lõi ngọc
        for y in range(0,6):
            dist = math.hypot(x-12.5, y-2.5); t = max(0, 1-dist/3.6)
            px[x,y] = (int(255*(.5+.5*t)), int(70+150*t), 255, 255)
    for x in range(10,16):               # halo
        for y in range(7,13):
            dist = math.hypot(x-12.5, y-9.5); a = int(max(0, 1-dist/3.4)*220)
            px[x,y] = (255,120,220,a)
    return img

os.makedirs(os.path.join(OUT, "font"), exist_ok=True); os.makedirs(os.path.join(OUT, "item"), exist_ok=True)
for k in range(N): wheel(k).save(os.path.join(OUT, f"font/wheel_{k}.png"))
for i, a in enumerate((40, 95, 150, 215)): overlay(a).save(os.path.join(OUT, f"font/overlay_{i}.png"))
wand_tex().save(os.path.join(OUT, "item/god_wand.png"))
print("OK")

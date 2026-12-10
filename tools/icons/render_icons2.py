#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 res/drawable/ic_win11_*.xml 的 pathData 渲染成一张对照图，用于目检形状。"""
import glob, os, re
import cairosvg

DRAW = "/workspace/baidupan-wear/app/src/main/res/drawable"
names = sorted(os.path.basename(p)[len("ic_win11_"):-4] for p in glob.glob(os.path.join(DRAW, "ic_win11_*.xml")))
COLS = 6
CELL = 90
rows = (len(names) + COLS - 1) // COLS
W, H = COLS * CELL, rows * (CELL + 22)

parts = ['<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d">' % (W, H, W, H),
         '<rect x="0" y="0" width="%d" height="%d" fill="#111111"/>' % (W, H)]

for idx, name in enumerate(names):
    xml = open(os.path.join(DRAW, "ic_win11_%s.xml" % name), encoding="utf-8").read()
    cx = (idx % COLS) * CELL + 10
    cy = (idx // COLS) * (CELL + 22) + 8
    scale = 70 / 24.0
    parts.append('<g transform="translate(%.2f,%.2f) scale(%.4f)">' % (cx, cy, scale))
    for m in re.finditer(r'<path android:pathData="([^"]+)"(.*?)/>', xml, re.S):
        d, attrs = m.group(1), m.group(2)
        stroke = 'none'
        fill = 'none'
        if 'strokeColor="#FFFFFFFF"' in attrs and 'strokeColor="@android:color/transparent"' not in attrs:
            stroke = '#FFFFFF'
        if 'fillColor="#FFFFFFFF"' in attrs:
            fill = '#FFFFFF'
        sw = '1.9' if stroke != 'none' else '0'
        parts.append('<path d="%s" fill="%s" stroke="%s" stroke-width="%s" stroke-linecap="round" stroke-linejoin="round"/>' % (d, fill, stroke, sw))
    parts.append('</g>')
    parts.append('<text x="%.1f" y="%.1f" fill="#888888" font-size="11" font-family="DejaVu Sans" text-anchor="middle">%s</text>'
                 % (cx + 35, cy + 80, name))

parts.append('</svg>')
svg = "\n".join(parts)
open("/workspace/icon_preview2.svg", "w", encoding="utf-8").write(svg)
cairosvg.svg2png(bytestring=svg.encode(), write_to="/workspace/icon_preview2.png", output_width=W * 2, output_height=H * 2)
print("ok", len(names), "icons ->", W, H)

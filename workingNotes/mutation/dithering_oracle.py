# Oracolo Floyd-Steinberg (Floyd & Steinberg, 1976): errore distribuito 7/16 a destra, 3/16 in basso a sinistra,
# 5/16 in basso, 1/16 in basso a destra; aritmetica intera con troncamento verso zero (come in Java) e clamp a 0..255.
# Palette di test: 8 colori, ogni canale quantizzato a 0 o 255 (>= 128 -> 255).
import math
W, H = 4, 3
IMG = [[0xFF7F3C90, 0xFF10F080, 0xFFC8C8C8, 0xFF402010],
       [0xFF808080, 0xFF7F7F7F, 0xFFFF0001, 0xFF0A64C8],
       [0xFF336699, 0xFFCC9966, 0xFF999999, 0xFF606060]]
def ch(p): return [(p >> s) & 0xFF for s in (24, 16, 8, 0)]
def pack(c): return (c[0] << 24) | (c[1] << 16) | (c[2] << 8) | c[3]
def nearest(p): return pack([0xFF] + [255 if v >= 128 else 0 for v in ch(p)[1:]])
def adjust(p, err, mul):
    return pack([min(255, max(0, v + math.trunc(e * mul / 16))) for v, e in zip(ch(p), err)])
img = [row[:] for row in IMG]
for y in range(H):
    for x in range(W):
        old = img[y][x]; new = nearest(old); img[y][x] = new
        err = [a - b for a, b in zip(ch(old), ch(new))]
        if x + 1 < W:
            img[y][x + 1] = adjust(img[y][x + 1], err, 7)
            if y + 1 < H: img[y + 1][x + 1] = adjust(img[y + 1][x + 1], err, 1)
        if y + 1 < H:
            img[y + 1][x] = adjust(img[y + 1][x], err, 5)
            if x - 1 >= 0: img[y + 1][x - 1] = adjust(img[y + 1][x - 1], err, 3)
for row in img: print(", ".join(f"0x{p:08X}" for p in row))

# Scenario 2: palette "floor a multipli di 16" su tutti i canali (alpha compreso), immagine 8x6 pseudo-casuale (LCG fisso)
def run(img, nearest_fn):
    h, w = len(img), len(img[0]); img = [r[:] for r in img]
    for y in range(h):
        for x in range(w):
            old = img[y][x]; new = nearest_fn(old); img[y][x] = new
            err = [a - b for a, b in zip(ch(old), ch(new))]
            if x + 1 < w:
                img[y][x + 1] = adjust(img[y][x + 1], err, 7)
                if y + 1 < h: img[y + 1][x + 1] = adjust(img[y + 1][x + 1], err, 1)
            if y + 1 < h:
                img[y + 1][x] = adjust(img[y + 1][x], err, 5)
                if x - 1 >= 0: img[y + 1][x - 1] = adjust(img[y + 1][x - 1], err, 3)
    return img
seed = 12345; IMG2 = []
for y in range(6):
    row = []
    for x in range(8):
        seed = (seed * 1103515245 + 12345) & 0x7FFFFFFF; row.append((seed & 0xFFFFFF) | 0x80000000 | ((seed >> 7) & 0x7F) << 24)
    IMG2.append(row)
floor16 = lambda p: pack([v & 0xF0 for v in ch(p)])
print("IN2"); [print(", ".join(f"0x{p:08X}" for p in r) + ",") for r in IMG2]
print("OUT2"); [print(", ".join(f"0x{p:08X}" for p in r) + ",") for r in run(IMG2, floor16)]

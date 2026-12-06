# Oracolo indipendente: formule standard sRGB (IEC 61966-2-1), CIE 1976 L*a*b*/L*u*v*, Hunter Lab, DIN 6176 (DIN99/DIN99o)
import math, colorsys
RX,RY,RZ=95.047,100.0,108.883; T0=0.008856; M=7.787037
def lin(c):
    c/=255; return ((c+0.055)/1.055)**2.4 if c>0.04045 else c/12.92
def rgb2xyz(r,g,b):
    R,G,B=(100*lin(v) for v in (r,g,b))
    return (R*0.4124564+G*0.3575761+B*0.1804375, R*0.2126729+G*0.7151522+B*0.0721750, R*0.0193339+G*0.1191920+B*0.9503041)
def f(t): return t**(1/3) if t>T0 else M*t+16/116
def xyz2lab(x,y,z):
    fx,fy,fz=f(x/RX),f(y/RY),f(z/RZ); return (max(0,116*fy-16),500*(fx-fy),200*(fy-fz))
def lab2lch(l,a,b):
    h=math.degrees(math.atan2(b,a)); return (l,math.hypot(a,b),h%360)
def xyz2luv(x,y,z):
    d=x+15*y+3*z; dr=RX+15*RY+3*RZ; L=116*f(y/100)-16
    return (L,13*L*(4*x/d-4*RX/dr),13*L*(9*y/d-9*RY/dr))
def xyz2hunter(x,y,z):
    s=math.sqrt(y); return (10*s,17.5*(1.02*x-y)/s,7*(y-0.847*z)/s)
def din99(l,a,b):  # DIN99 (fac 105.51, 16 gradi, 0.7, 0.045)
    ang=math.radians(16); e=a*math.cos(ang)+b*math.sin(ang); fo=0.7*(-a*math.sin(ang)+b*math.cos(ang)); G=math.hypot(e,fo)
    k=math.log(1+0.045*G)/(0.045*G); return (100/math.log(129/50)*math.log(1+0.0158*l),k*e,k*fo)
def din99o(l,a,b): # DIN99o (fac 303.67, 26 gradi, 0.83, 0.075/0.0435)
    ang=math.radians(26); e=a*math.cos(ang)+b*math.sin(ang); fo=0.83*(-a*math.sin(ang)+b*math.cos(ang)); G=math.hypot(e,fo)
    C=math.log(1+0.075*G)/0.0435; h=math.atan2(fo,e)+ang
    return (100/math.log(139/100)*math.log(1+0.0039*l),C*math.cos(h),C*math.sin(h))
def j(v): return ", ".join(repr(round(x,10)) for x in v)
print("// rgb, X, Y, Z, L, a, b, C, h, Lu, u, v, HL, Ha, Hb, d99L, d99a, d99b, d99oL, d99oa, d99ob, hslH, hslS, hslL, hsvS")
for c in (0xff0000,0x3c8dbc,0x050a0f,0xc08040,0x90d020,0x20e060,0x8040c0,0xd02090):
    r,g,b=c>>16,(c>>8)&255,c&255
    X=rgb2xyz(r,g,b); L=xyz2lab(*X); h,l_,s=colorsys.rgb_to_hls(r/255,g/255,b/255); _,sv,_=colorsys.rgb_to_hsv(r/255,g/255,b/255)
    print(f'"0x{c:06X}, {j(X)}, {j(L)}, {j(lab2lch(*L)[1:])}, {j(xyz2luv(*X))}, {j(xyz2hunter(*X))}, {j(din99(*L))}, {j(din99o(*L))}, {j((h,s,l_))}, {round(sv,10)!r}",')
# convertCieLabToArgbTest: L intero 0..255 scalato, matrice XYZ->RGB a 4 cifre
def labint2argb(Li,ai,bi):
    fy=(Li*100/255+16)/116; fx=ai/500+fy; fz=fy-bi/200
    inv=lambda t: t**3 if t**3>T0 else (t-16/116)/M
    x,y,z=RX*inv(fx)/100,RY*inv(fy)/100,RZ*inv(fz)/100
    R=x*3.2406+y*-1.5372+z*-0.4986; G=x*-0.9689+y*1.8758+z*0.0415; B=x*0.0557+y*-0.2040+z*1.0570
    p=lambda n: 1.055*n**(1/2.4)-0.055 if n>0.0031308 else 12.92*n
    cl=lambda v: min(255,max(0,int(math.floor(p(v)*255+0.5))))
    return 0xff000000|cl(R)<<16|cl(G)<<8|cl(B)
print("// labint -> argb")
for t in ((136,80,67),(142,-10,-30),(20,5,-5),(200,-60,40),(90,30,-70)):
    print(f'"{t[0]}, {t[1]}, {t[2]}, 0x{labint2argb(*t):08X}",')

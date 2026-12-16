from PIL import Image, ImageDraw, ImageFilter
from pathlib import Path
import numpy as np, random, math
W,H=720,1600
root=Path(__file__).resolve().parents[1]
output=root/'app/src/main/assets/wallpapers'
output.mkdir(parents=True,exist_ok=True)
def color(h): return tuple(int(h[i:i+2],16) for i in (0,2,4))
palette={
'dream':('e7dff0','9d99bc','f7eaf6','c1a8de',172),
'midnight':('191629','0d1022','413959','7466b6',220),
'sakura':('fae7e9','c5c9b9','fff4ec','ddb8cb',402),
'crystal':('dbe9f2','839db6','f0f6ff','9ad0e8',508),
}
yy,xx=np.mgrid[0:H,0:W]; x=xx/W; y=yy/H
for key,(start,end,glow,accent,seed) in palette.items():
    rng=random.Random(seed)
    rand=np.random.default_rng(seed)
    A=np.array(color(start)); B=np.array(color(end)); C=np.array(color(glow)); AC=color(accent)
    blend=(y*.70 + x*.16)[...,None]
    arr=A*(1-blend)+B*blend
    weight=(.53*np.exp(-(((x-.45)/.62)**2+((y-.55)/.43)**2)))[...,None]
    arr=(1-weight)*arr+C*weight
    arr+=rand.normal(0,.83,(H,W,1))
    img=Image.fromarray(np.uint8(np.clip(arr,0,255))).convert('RGBA')
    fg=Image.new('RGBA',(W,H))
    d=ImageDraw.Draw(fg)
    def line(points,c,w=1):d.line(points,fill=c,width=w,joint='curve')
    def glint(cx,cy,r,alpha):
        d.polygon([(cx,cy-r),(cx+r*.18,cy-r*.18),(cx+r,cy),(cx+r*.18,cy+r*.18),(cx,cy+r),(cx-r*.18,cy+r*.18),(cx-r,cy),(cx-r*.18,cy-r*.18)],fill=(255,253,255,alpha))
    if key=='dream':
        for k in range(7):
            coords=[]
            for i in range(101):
                t=i/100
                coords.append((W*(t*1.33-.16),H*(.71+k*.016+.115*math.sin(t*math.pi*1.56+k*.086))))
            line(coords,(255,251,255,57-5*k),1 if k%3 else 2)
        for k in range(8):
            d.arc((48+k*8,490+k*8,670-k*8,1160-k*8),196,343,fill=(255,248,255,22-k*2),width=2)
    if key=='midnight':
        for k in range(5):
            d.ellipse((94-k*28,575-k*9,655+k*28,1215+k*9),outline=(*AC,65-k*10),width=1)
        for i in range(133):
            cx=rng.uniform(30,W-30); cy=rng.uniform(100,H-100)
            r=rng.choice([.55,.8,1.15,1.55])
            d.ellipse((cx-r,cy-r,cx+r,cy+r),fill=(233,224,255,rng.randrange(42,170)))
        for a1,b1,a2,b2 in [(110,450,177,369),(177,369,244,459),(244,459,292,411),(514,1028,577,1111),(577,1111,622,1045)]:
            line([(a1,b1),(a2,b2)],(195,161,238,73))
            glint(a1,b1,5,155);glint(a2,b2,4,143)
    if key=='sakura':
        for i in range(34):
            cx=rng.choice([rng.uniform(12,W*.21),rng.uniform(W*.78,W-10)]);cy=rng.uniform(300,H-80)
            dx=rng.uniform(5,16);dy=rng.uniform(4,10); ang=rng.uniform(-1,1)
            pts=[]
            for k in range(40):
                t=math.tau*k/40
                u=dx*math.cos(t)*(1+0.22*math.sin(t)); v=dy*math.sin(t)
                pts.append((cx+u*math.cos(ang)-v*math.sin(ang),cy+u*math.sin(ang)+v*math.cos(ang)))
            d.polygon(pts,fill=(255,227,238,rng.randrange(65,145)),outline=(*AC,130))
        for i in range(4):
            pts=[]
            for j in range(100):
                t=j/99
                pts.append((W*(.06+t*.92),H*(.759+i*.012+.17*(t-.51)**2)))
            line(pts,(255,247,245,50-i*8),2)
    if key=='crystal':
        for i in range(7):
            cy=800+i*156
            for j in range(2):
                if j==0: pts=[(-44,cy+160),(45+i*15,cy),(121+i*18,cy-55),(123+i*20,cy+160)]
                else: pts=[(W+25,cy+90),(W-40-i*7,cy-190),(W-132-i*12,cy-95),(W-177-i*9,cy+200)]
                d.polygon(pts,fill=(214,246,255,15),outline=(242,253,255,72))
                line([pts[1],pts[3]],(*AC,80))
    if key!='midnight':
        for i in range(33):
            cx=rng.uniform(38,W-38);cy=rng.uniform(210,H-126)
            glint(cx,cy,rng.choice([2,3,4,5,8]),rng.randrange(65,164))
    full=Image.alpha_composite(img,fg).convert('RGB')
    full.save(output/(key+'.webp'),quality=93,method=6)

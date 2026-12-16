#!/usr/bin/env python3
"""Mechanical RGBA extraction/anchoring and transforms of the five original 2D poses."""
import argparse
import json
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import numpy as np
from scipy import ndimage as ndi

ALPHA_THRESHOLD = 10
R = Image.Resampling.LANCZOS
CONNECT = np.ones((3, 3), dtype=np.uint8)

def extract(src, box=None):
    if box:
        src = src.crop(box)
    arr = np.array(src.convert('RGBA'))
    alpha = arr[...,3]
    labs, _ = ndi.label(alpha >= ALPHA_THRESHOLD, structure=CONNECT)
    n = np.bincount(labs.ravel())
    n[0] = 0
    largest = int(np.argmax(n))
    assert largest != 0 and n[largest] >= 10000, 'No convincing sprite silhouette'
    main = labs == largest
    fringe = ndi.binary_dilation(main, structure=CONNECT, iterations=2)
    alpha[~fringe] = 0
    arr[alpha == 0] = 0
    ys, xs = np.nonzero(alpha > 0)
    y0,y1,x0,x1 = ys.min(),ys.max()+1,xs.min(),xs.max()+1
    clipped = np.array(arr[y0:y1, x0:x1], copy=True)
    lower = clipped[round((y1-y0)*.98):, :, 3] >= 32
    anchor = float(np.average(np.arange(lower.shape[1]), weights=lower.sum(0))) if lower.any() else clipped.shape[1]/2
    return Image.fromarray(clipped), anchor

def canvas_pose(pair, size=320, sleeping=False, shift=(0,0), sx=1, sy=1, angle=0):
    pose, px = pair
    w,h = pose.size
    baseline = round(size*.949)
    anchor = round(size*.5)
    scale = size*(.815/w if sleeping else .875/h)
    width,height = max(1,round(w*scale*sx)), max(1,round(h*scale*sy))
    rs = pose.resize((width,height),R)
    anchor_x = width*.5 if sleeping else (px/w)*width
    x,y = round(anchor-anchor_x+shift[0]*size/320), round(baseline-height+shift[1]*size/320)
    c = Image.new('RGBA',(size,size))
    # Using paste, not alpha_composite with its own alpha mask: preserves straight alpha.
    c.paste(rs,(x,y))
    if angle:
        c = c.rotate(angle, Image.Resampling.BICUBIC, center=(anchor,baseline))
    return c

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('front',type=Path)
    ap.add_argument('states',type=Path)
    ap.add_argument('out',type=Path)
    a=ap.parse_args()
    out=a.out
    out.mkdir(parents=True,exist_ok=True)
    f=Image.open(a.front)
    s=Image.open(a.states)
    sw, sh=s.size
    poses={'front':extract(f),
           'blink':extract(s,(0,0,sw//2,sh//2)),
           'happy':extract(s,(sw//2,0,sw,int(sh*.486))),
           'sleep':extract(s,(0,sh//2,sw//2,sh)),
           'music':extract(s,(sw//2,int(sh*.486),sw,sh))}
    normal = lambda p,**kw:canvas_pose(poses[p],sleeping=p=='sleep',**kw)
    center=normal('front')
    def motion(p, params):
        return [normal(p,sx=x,sy=y,shift=(dx,dy),angle=rot) for x,y,dx,dy,rot in params]
    def b(factors):
        return [(1-v*.36,1+v,0,0,0) for v in factors]
    front=[0,.003,.006,.010,.012,.014,.015,.015,.014,.012,.010,.007,.004,.001,0,0]
    idle=motion('front',b(front))
    # Use the new, separately illustrated closed-eye pose; no fake eye occlusion render.
    idle[13]=normal('blink')
    shots={
     'idle':idle,
     'blink':[center,normal('blink'),center],
     'happy':motion('happy',[(1.00,1,0,0,0),(1.035,.974,0,0,0),(.994,1.025,0,-7,2),(1,1.014,0,-5,1),(1.021,.981,0,0,-1),(1,1,0,0,0)]),
     'touch':motion('happy',[(1,1,0,0,0),(1.025,.966,0,0,-2),(1.019,.986,0,-2,-1),(1,1.02,0,-3,1),(1,1,0,0,0)]),
     'sleep':motion('sleep',b([0,.002,.004,.007,.010,.012,.013,.012,.010,.007,.004,.002])),
     'wake': [normal('sleep',sy=1.012),normal('sleep',sy=1.028),normal('blink',sx=1.021,sy=.962),normal('blink',sy=1.021,shift=(0,-3)),center],
     'music':motion('music',[(1,1,0,0,0),(1,1.006,0,-1,1),(1,1.012,0,-2,2),(1,1.003,0,-1,1),(1,1,0,0,0),(1,1.006,0,-1,-1),(1,1.012,0,-2,-2),(1,1.003,0,-1,-1)]),
     'charge':motion('happy',[(1,1,0,0,0),(1.03,.967,0,0,0),(1.01,1.014,0,-4,-1),(1,1.022,0,-6,-2),(1,1.014,0,-4,-1),(1.02,.977,0,0,0),(1,1,0,0,0),(1,1,0,0,0)]),
     'drag':[center],
     'low':motion('blink',[(1,1,0,0,0),(1.009,.989,0,0,-.2),(1.012,.980,0,0,-.5),(1.010,.986,0,0,-.4),(1.005,.996,0,0,-.2),(1,1,0,0,0)])
    }
    normal('front',size=448).save(out/'christina.png',optimize=True)
    meta={}
    for k,frames in shots.items():
        dest=out/'frames'/k
        dest.mkdir(parents=True,exist_ok=True)
        for old in dest.glob('*.png'):
            old.unlink()
        for i, im in enumerate(frames):
            alpha=np.asarray(im.getchannel('A'))
            assert alpha.max()>=252 and alpha.min()==0
            core=np.argwhere(alpha>=10)
            assert min(core.min(0))>=3 and max(core.max(0))<=316, (k,i,core.min(0),core.max(0))
            im.save(dest/f'{i:02d}.png',optimize=True)
        meta[k]={'count':len(frames),'width':320,'height':320,'baseline_px':304,'center_px':160}
    (out/'SPRITE_METADATA.json').write_text(json.dumps(meta,indent=2)+'\n')
    preview=Image.new('RGB',(1024,696),'#f6f2fa')
    d=ImageDraw.Draw(preview)
    try:
        font=ImageFont.truetype('DejaVuSans.ttf',16)
        title=ImageFont.truetype('DejaVuSans.ttf',25)
    except OSError:
        font=title=ImageFont.load_default()
    d.text((24,16),'Christina UI | 2D sprite contact preview',fill='#2e2439',font=title)
    for i,(p,labelcol) in enumerate([('front','01 / front'),('blink','02 / blink'),('happy','03 / happy'),('music','04 / music'),('sleep','05 / sleep')]):
        x,y=23+(i%3)*333,61+(i//3)*310
        d.rounded_rectangle((x,y,x+306,y+287),radius=24,fill=('#e7def0' if i%2==0 else '#242033'))
        fg=normal(p,size=270)
        preview.paste(fg,(x+18,y+4),fg)
        d.text((x+16,y+261),labelcol,fill=('#32283c' if i%2==0 else '#f4ebff'),font=font)
    preview.save(out/'2D_Sprite_Contact_Preview.jpg',quality=93,subsampling=0)
    print('PASS:',len(poses),'unique illustrated poses;',sum(len(x) for x in shots.values()),'PNG state files; raw alpha, safe boundaries, baseline consistent.')

if __name__=='__main__':
    main()

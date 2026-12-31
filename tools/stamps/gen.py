"""Made-up stamps: dots, pressed letters and thin lines, on paper that's lit, tilted, noisy and blurred."""
import random, glob, numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops
F5='''0 01110 10001 10001 10001 10001 10001 01110|01110 10001 10011 10101 11001 10001 01110|11111 10001 10001 10001 10001 10001 11111|01110 10001 10001 10001 10001 10001 11111
1 00100 01100 00100 00100 00100 00100 01110|00100 01100 00100 00100 00100 00100 00100|00010 00110 01010 00010 00010 00010 00010
2 01110 10001 00001 00010 00100 01000 11111|01110 10001 00001 00110 01000 10000 11111|11111 00001 00001 11111 10000 10000 11111|11110 00001 00001 01110 10000 10000 11111
3 11111 00010 00100 00010 00001 10001 01110|11110 00001 00001 01110 00001 00001 11110|01110 10001 00001 00110 00001 10001 01110|11111 00001 00001 01111 00001 00001 11111
4 00010 00110 01010 10010 11111 00010 00010|00100 01000 10010 10010 11111 00010 00010|10010 10010 10010 10010 11111 00010 00010|00010 00110 01010 11111 00010 00010 00010
5 11111 10000 11110 00001 00001 10001 01110|11111 10000 10000 11110 00001 00001 11110|11111 10000 10000 11111 00001 00001 11111
6 00110 01000 10000 11110 10001 10001 01110|01110 10000 10000 11110 10001 10001 01110|01110 10001 10000 11110 10001 10001 01110
7 11111 00001 00010 00100 01000 01000 01000|11111 00001 00001 00010 00100 00100 00100|11111 00001 00001 00110 01000 01000 01000|11111 10001 00001 00010 00100 00100 00100
8 01110 10001 10001 01110 10001 10001 01110|11111 10001 10001 01110 10001 10001 11111|01110 10001 10001 01110 10001 10001 11111
9 01110 10001 10001 01111 00001 00010 01100|01110 10001 10001 01111 00001 00001 01110|01110 10001 10001 01111 00001 00001 00110|11111 10001 10001 11111 00001 00001 00111|01110 10001 10001 01111 00001 10001 01110
A 01110 10001 10001 11111 10001 10001 10001|00100 01010 10001 10001 11111 10001 10001|11111 10001 10001 11111 10001 10001 10001
B 11110 10001 10001 11110 10001 10001 11110|11110 01001 01001 01110 01001 01001 11110
C 01110 10001 10000 10000 10000 10001 01110|01111 10000 10000 10000 10000 10000 01111
D 11110 10001 10001 10001 10001 10001 11110|11100 10010 10001 10001 10001 10010 11100
E 11111 10000 10000 11110 10000 10000 11111
F 11111 10000 10000 11110 10000 10000 10000
G 01110 10001 10000 10111 10001 10001 01111|01110 10001 10000 10011 10001 10001 01110
H 10001 10001 10001 11111 10001 10001 10001
I 01110 00100 00100 00100 00100 00100 01110
J 00111 00010 00010 00010 00010 10010 01100|00001 00001 00001 00001 00001 10001 01110|00001 00001 00001 00001 10001 10001 01110
K 10001 10010 10100 11000 10100 10010 10001
L 10000 10000 10000 10000 10000 10000 11111
M 10001 11011 10101 10101 10001 10001 10001
N 10001 11001 10101 10011 10001 10001 10001|10001 10001 11001 10101 10011 10001 10001
P 11110 10001 10001 11110 10000 10000 10000
R 11110 10001 10001 11110 10100 10010 10001
S 01111 10000 10000 01110 00001 00001 11110|01110 10001 10000 01110 00001 10001 01110
T 11111 00100 00100 00100 00100 00100 00100
U 10001 10001 10001 10001 10001 10001 01110
V 10001 10001 10001 10001 10001 01010 00100
W 10001 10001 10001 10101 10101 10101 01010
X 10001 10001 01010 00100 01010 10001 10001
Y 10001 10001 01010 00100 00100 00100 00100
Z 11111 00001 00010 00100 01000 10000 11111
- 00000 00000 00000 01110 00000 00000 00000|00000 00000 00000 00000 01100 00000 00000|00000 00000 00000 11111 00000 00000 00000
/ 00001 00001 00010 00100 01000 10000 10000|00000 00001 00010 00100 01000 10000 00000
. 00000 00000 00000 00000 00000 01100 01100|00000 00000 00000 00000 00000 00000 00100'''
G={l[0]:[[[c=='1' for c in r] for r in v.split()] for v in l[2:].split('|')] for l in F5.split('\n')}
CH=''.join(G); ID={c:i+1 for i,c in enumerate(CH)}
TT=[p for p in glob.glob('/usr/share/fonts/**/*.ttf',recursive=True) if any(k in p for k in('DejaVuSans','Liberation')) and 'Oblique' not in p and 'Italic' not in p]
# An O can't be told from a zero on a stamp: both are 0 here, and what a date or lot means decides later.
def text(r):
    k=r.random(); y=str(r.randint(2024,2036)); m=r.randint(1,12); two=r.choice('JA FE MR AL MA JN JL AU SE 0C N0 DE'.split()); three=r.choice('JAN FEB MAR APR MAY JUN JUL AUG SEP 0CT N0V DEC'.split()); s=r.choice('-/. ').strip()
    if k<.1: return f'{y}{s}{two}'
    if k<.17: return f'{y}{s}{m:02d}'
    if k<.24: return f'{m:02d}{s or "/"}{y}'
    if k<.3: return r.choice([f'{y}{s}{three}',f'{three}{y}',f'{r.randint(1,31):02d}{three}{y}',f'{y}{s}{m:02d}{s}{r.randint(1,31):02d}'])
    n=r.randint(4,10); d='0123456789'; a='ABCDEFGHJKLMNPRSTUVWXYZ'
    if k<.6: return ''.join(r.choice(d) for _ in range(n))
    if k<.85:
        t=[r.choice(d) for _ in range(n)]
        for _ in range(r.randint(1,2)): t[r.choice([0,0,1,n-1,n-1,r.randrange(n)])]=r.choice(a)
        return ''.join(t)
    return ''.join(r.choice(CH) for _ in range(n))
def dots(r,texts):
    """Letters as dots, or lines through them; white on black."""
    sx=r.uniform(5,11); sy=r.uniform(6,9); rad=r.uniform(.3,.72)*min(sx,sy); gap=r.uniform(1,3.4); skew=r.uniform(-.5,.5); wave=r.uniform(0,.5)
    line=r.random()<.3; var={c:r.randrange(len(v)) for c,v in G.items()}
    if line: rad=r.uniform(.12,.3)*sy
    L=max(len(t) for t in texts); W=int(L*(5+gap)*sx+40); pitch=r.uniform(7.6,10)*sy
    im=Image.new('L',(W,int(7*sy+(len(texts)-1)*pitch+60)),0); d=ImageDraw.Draw(im); rows=[]
    slash=line and r.random()<.7
    for k,t in enumerate(texts):
        x=20.; y0=30+k*pitch; rows.append((y0-sy/2,y0+6.5*sy)); x+=r.uniform(-1,1)*sx*(k>0)
        for ch in t:
            g=G[ch][var[ch] if ch!='0' or not slash else 1]; w=r.uniform(-wave,wave)*sy
            p=[(x+c*sx+rr*skew+r.gauss(0,.06)*sx,y0+rr*sy+w+r.gauss(0,.06)*sy,c,rr) for rr,row in enumerate(g) for c,v in enumerate(row) if v and r.random()>.012]
            if line:
                for a in p:
                    for b in p:
                        if a<b and max(abs(a[2]-b[2]),abs(a[3]-b[3]))==1 and (a[2]==b[2] or a[3]==b[3] or not(any(q[2]==a[2] and q[3]==b[3] for q in p) or any(q[2]==b[2] and q[3]==a[3] for q in p))): d.line([a[0],a[1],b[0],b[1]],fill=255,width=max(2,int(2*rad)))
            for a in p:
                q=rad*r.uniform(.85,1.12); d.ellipse([a[0]-q,a[1]-q,a[0]+q,a[1]+q],fill=255)
            x+=(5+gap)*sx
    return im,rows,(20,W-20-gap*sx)
def letters(r,texts):
    f=ImageFont.truetype(r.choice(TT),r.randint(44,64)); lead=r.uniform(0,.9); ws=[]
    H=f.size; pitch=H*r.uniform(1.05,1.7); W=int(max(sum(f.getlength(c)+lead*H*.6 for c in t) for t in texts)+60)
    im=Image.new('L',(W,int(H*1.3+(len(texts)-1)*pitch+60)),0); d=ImageDraw.Draw(im); rows=[]
    for k,t in enumerate(texts):
        x=20.; b=f.getbbox('0'); y=30+k*pitch; rows.append((y+b[1],y+b[3]))
        for c in t: d.text((x,y+r.uniform(-1,1)),c,fill=r.randint(140,255) if lead>.3 else 255,font=f); x+=f.getlength(c)+lead*H*.6
        ws.append(x-lead*H*.6)
    return im,rows,(20,max(ws))
def sample(r,hard=1.):
    n=r.choice([1,2,2,2,3]) if hard==1 else 1; ts=[text(r) if hard==1 else text(r)[:4] for _ in range(n)]; me=r.randrange(n)
    im,rows,(x0,x1)=(dots if r.random()<.72 else letters)(r,ts)
    # The width of this row alone isn't known in the app either, so there can be room after it.
    im=im.filter(ImageFilter.GaussianBlur(r.uniform(.4,2.6)))
    ang=r.uniform(-3,3); im=im.rotate(ang,Image.BICUBIC,center=((x0+x1)/2,sum(rows[me])/2))
    m=np.asarray(im,np.float32)/255; H,W=m.shape
    yy,xx=np.mgrid[0:H,0:W]; rs=np.random.RandomState(r.randrange(1<<30))
    bg=r.uniform(.25,.95)+r.uniform(-.25,.25)*(xx/W-.5)+r.uniform(-.2,.2)*(yy/H-.5)
    if r.random()<.3:   # pressed in: one side lit, the other in the shade
        k=r.randint(1,3); a=np.roll(m,(k,-k),(0,1)); b=np.roll(m,(-k,k),(0,1)); q=r.uniform(.1,.4)
        g=bg+q*r.choice([-1,1])*(a-b)-r.uniform(0,.08)*m
    else:
        ink=r.uniform(0,.2) if r.random()<.75 else min(1.1,float(bg.mean())+r.uniform(.25,.5))
        if abs(ink-bg.mean())<.2: ink=0
        g=bg*(1-m*r.uniform(.6,1))+ink*m*r.uniform(.6,1)
    g=g+rs.randn(H,W)*r.uniform(0,.05)*r.random()*hard
    if r.random()<.4*hard: s=rs.randn(H//8+1,W//8+1)*r.uniform(0,.05); g+=np.asarray(Image.fromarray(s.astype(np.float32)).resize((W,H)))
    t,b=rows[me]; h=b-t
    c=(max(0,int(x0-h*r.uniform(.05,.6))),max(0,int(t-h*r.uniform(.02,.32))),min(W,int(x1+h*r.uniform(.05,.6))),min(H,int(b+h*r.uniform(.02,.32))))
    return norm(g[c[1]:c[3],c[0]:c[2]],r.uniform(.8,1.25)),ts[me]
HH=32
def norm(g,stretch=1.):
    """A row as the network gets it: 32 high, its shape kept, light and contrast evened out."""
    w=int(np.clip(g.shape[1]*HH/g.shape[0]*stretch,40,320)); a=np.asarray(Image.fromarray(g.astype(np.float32)).resize((w,HH),Image.BILINEAR if g.shape[0]<HH else Image.BOX))
    lo,hi=np.percentile(a,3),np.percentile(a,97); a=(a-(lo+hi)/2)/max(hi-lo,.03)*2
    return np.clip(a,-2,2).astype(np.float32)
if __name__=='__main__':
    r=random.Random(5); s=Image.new('L',(1320,18*40),90)
    for k in range(72):
        a,t=sample(r); s.paste(Image.fromarray(((a+2)*63).astype(np.uint8)),(k%4*330,k//4*40)); 
    s.save('gen.png')

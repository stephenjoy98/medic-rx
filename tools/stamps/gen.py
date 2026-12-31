"""Made-up stamps: dots, pressed letters and thin lines, on paper that's lit, tilted, noisy and blurred."""
import random, glob, os, numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops
F5='''0 01110 10001 10001 10001 10001 10001 01110|01110 10001 10011 10101 11001 10001 01110|11111 10001 10001 10001 10001 10001 11111|01110 10001 10001 10001 10001 10001 11111
1 00100 01100 00100 00100 00100 00100 01110|00100 01100 00100 00100 00100 00100 00100|00010 00110 01010 00010 00010 00010 00010
2 01110 10001 00001 00010 00100 01000 11111|01110 10001 00001 00110 01000 10000 11111|11111 00001 00001 11111 10000 10000 11111|11110 00001 00001 01110 10000 10000 11111
3 11111 00010 00100 00010 00001 10001 01110|11110 00001 00001 01110 00001 00001 11110|01110 10001 00001 00110 00001 10001 01110|11111 00001 00001 01111 00001 00001 11111
4 00010 00110 01010 10010 11111 00010 00010|00100 01000 10010 10010 11111 00010 00010|10010 10010 10010 10010 11111 00010 00010|00010 00110 01010 11111 00010 00010 00010
5 11111 10000 11110 00001 00001 10001 01110|11111 10000 10000 11110 00001 00001 11110|11111 10000 10000 11111 00001 00001 11111
6 00110 01000 10000 11110 10001 10001 01110|10000 10000 10000 11111 10001 10001 11111|11111 10000 10000 11111 10001 10001 11111|01110 10000 10000 11110 10001 10001 01110|01110 10001 10000 11110 10001 10001 01110
7 11111 00001 00010 00100 01000 01000 01000|11111 00001 00001 00010 00100 00100 00100|11111 00001 00001 00110 01000 01000 01000|11111 10001 00001 00010 00100 00100 00100
8 01110 10001 10001 01110 10001 10001 01110|11111 10001 10001 01110 10001 10001 11111|01110 10001 10001 01110 10001 10001 11111
9 01110 10001 10001 01111 00001 00010 01100|01110 10001 10001 01111 00001 00001 01110|01110 10001 10001 01111 00001 00001 00110|11111 10001 10001 11111 00001 00001 00111|11111 10001 10001 11111 00001 00001 00001|11111 10001 10001 11111 00001 00001 11111|01110 10001 10001 01111 00001 10001 01110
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
. 00000 00000 00000 00000 00000 01100 01100|00000 00000 00000 00000 00000 00000 00100
Q 01110 10001 10001 10001 10101 10010 01101|01110 10001 10001 10001 10001 10101 01110|11111 10001 10001 10001 10101 10010 11101|01110 10001 10001 10001 10101 10011 01111'''
# Q comes last, so that the other letters kept their numbers when it was added.
G={l[0]:[[[c=='1' for c in r] for r in v.split()] for v in l[2:].split('|')] for l in F5.split('\n')}
CH=''.join(G); ID={c:i+1 for i,c in enumerate(CH)}
# More letter shapes from Google Fonts, all under the SIL Open Font License (fonts.sh fetches them). Not here on purpose: the fonts of
# the boxes the reader is measured on (Doto, Overpass Mono, Share Tech Mono, VT323, Roboto Mono).
MORE=sorted(glob.glob(os.path.dirname(os.path.abspath(__file__))+'/fonts/*.ttf'))
TT=MORE*2+[p for p in glob.glob('/usr/share/fonts/**/*.ttf',recursive=True) if any(k in p for k in('DejaVuSans','Liberation')) and 'Oblique' not in p and 'Italic' not in p]
# An O can't be told from a zero on a stamp: both are 0 here, and what a date or lot means decides later.
def text(r):
    k=r.random(); y=str(r.randint(2024,2036)); m=r.randint(1,12); two=r.choice('JA FE MR AL MA JN JL AU SE 0C N0 DE'.split()); three=r.choice('JAN FEB MAR APR MAY JUN JUL AUG SEP 0CT N0V DEC'.split()); s=r.choice('-/. ').strip()
    if k<.1: return f'{y}{s}{two}'
    if k<.17: return f'{y}{s}{m:02d}'
    if k<.24: return f'{m:02d}{s or "/"}{y}'
    if k<.3: return r.choice([f'{y}{s}{three}',f'{three}{y}',f'{r.randint(1,31):02d}{three}{y}',f'{y}{s}{m:02d}{s}{r.randint(1,31):02d}'])
    if k<.34: return f'{y}.{m:02d}.{r.randint(1,31):02d}'
    n=r.randint(4,10); d='0123456789'; a='ABCDEFGHJKLMNPQQRSTUVWXYZ'
    if k<.62: return ''.join(r.choice(d) for _ in range(n))
    if k<.92:
        t=[r.choice(d) for _ in range(n)]
        for _ in range(r.randint(1,2)): t[r.choice([0,0,1,n-1,n-1,r.randrange(n)])]=r.choice(a)
        if r.random()<.3: t[r.choice([0,n-1,r.randrange(n)])]='Q'   # far more often than on real boxes, or it's taken for a 0
        return ''.join(t)+(f'-{r.randint(0,99):02d}' if n<9 and r.random()<.15 else '')
    return ''.join(r.choice(CH) for _ in range(n))
def dots(r,texts):
    """Letters as dots, or lines through them; white on black."""
    sy=r.uniform(6,9); sx=sy*r.uniform(.72,1.7); rad=r.uniform(.3,.72)*min(sx,sy); gap=r.uniform(1,3.4); skew=r.uniform(-.5,.5); wave=r.uniform(0,.5); sag=r.uniform(-1,1)*.0004*r.random()
    if r.random()<.25: sx=sy*r.uniform(.42,.8); rad=r.uniform(.5,.75)*sx; gap=r.uniform(-.15,1.3)   # tall and narrow: dots run into bars, letters into each other
    line=r.random()<.3; var={c:r.randrange(len(v)) for c,v in G.items()}
    if line: rad=r.uniform(.12,.3)*sy
    L=max(len(t) for t in texts); W=int(L*(5+gap)*sx+40); pitch=r.uniform(7.6,10)*sy
    im=Image.new('L',(W,int(7*sy+(len(texts)-1)*pitch+60)),0); d=ImageDraw.Draw(im); rows=[]
    slash=line and r.random()<.7
    for k,t in enumerate(texts):
        x=20.; y0=30+k*pitch; rows.append((y0-sy/2,y0+6.5*sy)); x+=r.uniform(-1,1)*sx*(k>0)
        for ch in t:
            g=G[ch][var[ch] if ch!='0' or not slash else 1]; w=r.uniform(-wave,wave)*sy+sag*(x-W/2)**2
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
    f=ImageFont.truetype(r.choice(TT),r.randint(44,64)); lead=r.choice([0,r.uniform(0,.9)]); ws=[]; zero=r.choice('000O')
    H=f.size; pitch=H*r.uniform(1.05,1.7); W=int(max(sum(f.getlength(c)+lead*H*.6 for c in t) for t in texts)+60)
    im=Image.new('L',(W,int(H*1.3+(len(texts)-1)*pitch+60)),0); d=ImageDraw.Draw(im); rows=[]
    for k,t in enumerate(texts):
        x=20.; b=f.getbbox('0'); y=30+k*pitch; rows.append((y+b[1],y+b[3]))
        for c in t: d.text((x,y+r.uniform(-1,1)),c.replace('0',zero),fill=r.randint(140,255) if lead>.3 else 255,font=f); x+=f.getlength(c)+lead*H*.6
        ws.append(x-lead*H*.6)
    return im,rows,(20,max(ws))
def sample(r,hard=1.):
    """One row as the network gets it, with its text. Every 14th has nothing to read: bare paper, or halves of two rows."""
    n=r.choice([1,2,2,2,3]) if hard==1 else 1; ts=[text(r) if hard==1 else text(r)[:4] for _ in range(n)]; me=r.randrange(n)
    im,rows,(x0,x1)=(dots if r.random()<.62 else letters)(r,ts)
    im=im.filter(ImageFilter.GaussianBlur(r.uniform(.4,2.6) if r.random()<.85 else r.uniform(2.6,3.6)))
    if r.random()<.12: im=im.filter(ImageFilter.Kernel((5,5),[0]*10+[1]*5+[0]*10 if r.random()<.5 else [0,0,1,0,0]*5,5))   # moved a little
    ang=r.uniform(-3,3); im=im.rotate(ang,Image.BICUBIC,center=((x0+x1)/2,sum(rows[me])/2))
    m=np.asarray(im,np.float32)/255; t,b=rows[me]; h=b-t
    side=lambda: h*(r.uniform(.05,.6) if r.random()<.75 else r.uniform(.6,4))
    x,X=int(x0-side()),int(x1+side()); p=max(0,-x),max(0,X-m.shape[1]); m=np.pad(m,((40,40),p)); H,W=m.shape
    x,X,rows=x+p[0],X+p[0],[(i+40,j+40) for i,j in rows]
    bare=hard==1 and r.random()<.07
    if bare and (n==1 or r.random()<.5): m=m*0
    yy,xx=np.mgrid[0:H,0:W]; rs=np.random.RandomState(r.randrange(1<<30))
    bg=r.uniform(.25,.95)+r.uniform(-.3,.3)*(xx/W-.5)+r.uniform(-.2,.2)*(yy/H-.5)
    if r.random()<.34:   # pressed in: one side lit, the other in the shade
        k=r.randint(1,3); a=np.roll(m,(k,-k),(0,1)); b=np.roll(m,(-k,k),(0,1)); q=r.uniform(.06,.4)
        g=bg+q*r.choice([-1,1])*(a-b)-r.uniform(0,.08)*m*r.random(); grain=r.uniform(0,q*.16)
    else:
        ink=r.uniform(0,.2) if r.random()<.75 else min(1.1,float(bg.mean())+r.uniform(.2,.5))
        if abs(ink-bg.mean())<.2: ink=0
        q=r.uniform(.45,1); g=bg*(1-m*q)+ink*m*q; grain=r.uniform(0,.05)*r.random()
    if hard==1 and r.random()<.08:   # printed on a pattern of small dots
        s=r.uniform(3,7)*h/50; a=r.uniform(0,3.14); u,v=xx*np.cos(a)+yy*np.sin(a),yy*np.cos(a)-xx*np.sin(a); g=g+r.uniform(.03,.16)*np.sin(u*2*np.pi/s)*np.sin(v*2*np.pi/s)
    if hard==1 and r.random()<.12:   # shiny: a light or two on it
        for _ in range(r.randint(1,2)):
            a=r.uniform(-.6,.6); u,v=xx-r.uniform(x,X),yy-r.uniform(rows[me][0]-h,rows[me][1]+h); u,v=u*np.cos(a)+v*np.sin(a),v*np.cos(a)-u*np.sin(a)
            g=g+r.uniform(.15,.7)*np.exp(-((u/h/r.uniform(.3,2.5))**2+(v/h/r.uniform(.1,.5))**2)**r.choice([1,3]))
        g=np.clip(g,0,1.05)
    g=g+rs.randn(H,W)*grain*hard
    if r.random()<.4*hard: g+=np.asarray(Image.fromarray((rs.randn(H//8+1,W//8+1)*grain).astype(np.float32)).resize((W,H)))
    t,b=rows[me]; h=b-t; want=ts[me]
    # The row is found by its ink, so there's paper around it, more or less, and often some of the next row.
    y0,y1=t-h*r.uniform(-.06,.42),b+h*r.uniform(-.06,.42)
    if bare:
        want=''
        if m.any():   # as if the row was looked for between two
            o=rows[me+1 if me+1<n else me-1]; mid=(t+b+o[0]+o[1])/4
            if abs(o[0]-t)>h*1.3: return sample(r,hard)
            y0,y1=mid-h/2,mid+h/2
    c=g[max(0,int(y0)):int(y1),x:X]
    if hard==1 and r.random()<.5:   # as small as in a camera's picture
        z=r.uniform(16,40)/c.shape[0]
        if z<1: c=np.asarray(Image.fromarray(c.astype(np.float32)).resize((max(8,int(c.shape[1]*z)),int(c.shape[0]*z)),Image.BOX))
    return norm(c,r.uniform(.85,1.2)),want
HH=32
def norm(g,stretch=1.):
    """A row as the network gets it: 32 high, its shape kept, light and contrast evened out."""
    w=int(np.clip(g.shape[1]*HH/g.shape[0]*stretch,40,400)); a=np.asarray(Image.fromarray(g.astype(np.float32)).resize((w,HH),Image.BILINEAR if g.shape[0]<HH else Image.BOX))
    lo,hi=np.percentile(a,3),np.percentile(a,97); a=(a-(lo+hi)/2)/max(hi-lo,.03)*2
    return np.clip(a,-2,2).astype(np.float32)
if __name__=='__main__':
    r=random.Random(5); s=Image.new('L',(1320,18*40),90)
    for k in range(72):
        a,t=sample(r); s.paste(Image.fromarray(((a+2)*63).astype(np.uint8)),(k%4*330,k//4*40)); 
    s.save('gen.png')

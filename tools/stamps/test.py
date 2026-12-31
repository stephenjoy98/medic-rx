"""Reads every test line, cropped 20 slightly different ways: python test.py. Uses net.pt."""
import json,os,random,numpy as np,torch
from PIL import Image,ImageFilter
from net import Net,decode; from gen import norm
HERE=os.path.dirname(os.path.abspath(__file__)); S=HERE+'/../smoke/'
# Lines cut from real photos, kept out of the repo: [[picture, text, [left, top, right, bottom], tilt], …]
P=HERE+'/private/lines.json'; REAL=json.load(open(P)) if os.path.exists(P) else []
T=[('stamped','497090',(366,232,690,302),0),('stamped','2028-JA',(366,298,742,366),0),('askew','497090',(370,232,770,308),1),('askew','2028-JA',(370,296,832,372),1.5),
('wide','497090',(362,238,680,304),4),('wide','2028-JA',(362,286,730,356),4),('october','K93095',(420,236,834,312),2),('october','2027-0C',(420,304,900,376),2.5),
('pressed','10527K',(316,256,712,340),-4),('pressed','2028-05',(320,340,780,426),-4),('away','09/2027',(196,140,546,206),0),('away','5263181940',(156,216,652,282),0)]
LINES=[(HERE+'/private/'+f,t,b,a) for f,t,b,a in REAL]+[(S+n+'.png',t,b,a) for n,t,b,a in T]
def rows():
    for f,t,b,a in LINES: yield t,next(crops(Image.open(f),b,a,None))
def crops(im,b,a,r):
    im=im.convert('L').rotate(a,Image.BICUBIC,center=((b[0]+b[2])/2,(b[1]+b[3])/2)); h=b[3]-b[1]
    yield im.crop(b)
    for _ in range(19):
        c=[b[0]-h*r.uniform(0,.35),b[1]+h*r.uniform(-.1,.08),b[2]+h*r.uniform(0,.5),b[3]+h*r.uniform(-.08,.1)]
        i=im.rotate(r.uniform(-1.5,1.5),Image.BICUBIC,center=((b[0]+b[2])/2,(b[1]+b[3])/2)).crop([int(v) for v in c])
        k=r.uniform(.45,1); yield i.resize((int(i.width*k),int(i.height*k)),Image.BOX).filter(ImageFilter.GaussianBlur(r.uniform(0,1.2)))
if __name__=='__main__':
    torch.set_num_threads(1); n=Net(); n.load_state_dict(torch.load('net.pt')); n.eval(); r=random.Random(3)
    tot={}
    for f,t,b,a in LINES:
        name=os.path.basename(f)[:-4]; im=Image.open(f); out=[]
        with torch.no_grad():
            for i in crops(im,b,a,r): out.append(decode(n(torch.from_numpy(norm(np.asarray(i,np.float32)/255))[None,None])[0]))
        ok=sum(o==t for o,_ in out); bad={}
        for o,q in out:
            if o!=t: bad[o]=max(bad.get(o,0),round(q,2))
        k='real' if 'private' in f else 'test'; tot[k]=tot.get(k,0)+ok; tot['sure and wrong']=tot.get('sure and wrong',0)+sum(o!=t and q>.9 for o,q in out)
        print(f'{name:8}{t:11}{ok:3}/20  first: {out[0][0]:11}',dict(list(bad.items())[:5]))
    print(tot,f'of {20*len(REAL)} real, {20*len(T)} test')

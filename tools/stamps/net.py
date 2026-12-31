import torch, torch.nn as nn
from gen import CH
def cb(i,o,k=3,s=1,p=None): return nn.Sequential(nn.Conv2d(i,o,k,s,k//2 if p is None else p,bias=False),nn.BatchNorm2d(o),nn.ReLU())
class Net(nn.Module):
    """Only convolutions, so it's small and any width goes in. 32 x W in, W/4 columns out."""
    def __init__(s,a=12,b=32,c=64,d=112):
        super().__init__()
        s.f=nn.Sequential(cb(1,a),nn.MaxPool2d(2),cb(a,b),cb(b,b),nn.MaxPool2d(2),cb(b,c),cb(c,c),nn.MaxPool2d((2,1)),cb(c,d,(4,1),1,0),cb(d,d,(1,7),1,(0,3)),cb(d,d,(1,5),1,(0,2)),nn.Dropout(.1),nn.Conv2d(d,len(CH)+1,1))
    def forward(s,x): return s.f(x)[:,:,0,:]   # N, classes, columns
def decode(lp):
    """Best path, and how sure it is of its least sure letter."""
    p,i=lp.softmax(0).max(0); out='';sure=1.;prev=0;best=0
    for q,k in zip(p.tolist(),i.tolist()):
        if k and k!=prev: out+=CH[k-1]; best=q
        elif k: best=max(best,q)
        if k!=prev and prev: pass
        prev=k
        if k: last=best
    # least sure letter: the highest of each run
    runs=[];prev=0
    for q,k in zip(p.tolist(),i.tolist()):
        if k:
            if k==prev: runs[-1]=max(runs[-1],q)
            else: runs.append(q)
        prev=k
    return out,min(runs or [0])

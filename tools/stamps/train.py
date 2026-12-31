"""Trains the stamp reader on made-up stamps only: python train.py <minutes>. Writes net.pt."""
import os,random,sys,time,numpy as np,torch
from torch.utils.data import IterableDataset,DataLoader,get_worker_info
from gen import sample,ID,HH; from net import Net,decode; from gen import norm; from test import rows
MIN=float(sys.argv[1]); torch.set_num_threads(int(os.environ.get('T','2'))); B=64
import multiprocessing as mp
EASY=mp.Value('i',1)   # short and clean lines only, until those are read: from the hard ones alone it doesn't get going
class D(IterableDataset):
    def __iter__(s):
        r=random.Random(time.time_ns()+get_worker_info().id); t0=time.time()
        while True:
            it=[]
            while len(it)<B:
                try: it.append(sample(r,1. if EASY.value==0 and r.random()<.94 else .2))
                except Exception: pass
            W=(max(a.shape[1] for a,_ in it)+3)//4*4; x=np.zeros((B,1,HH,W),np.float32)
            for k,(a,_) in enumerate(it): x[k,0,:,:a.shape[1]]=a; x[k,0,:,a.shape[1]:]=a[:,-1:]
            yield torch.from_numpy(x),torch.tensor([ID[c] for _,t in it for c in t]),torch.tensor([len(t) for _,t in it]),[t for _,t in it]
if __name__=='__main__':
    n=Net()
    if len(sys.argv)>2: n.load_state_dict(torch.load(sys.argv[2]))   # goes on from there
    print(sum(p.numel() for p in n.parameters()),'parameters',flush=True)
    o=torch.optim.AdamW(n.parameters(),2e-3,weight_decay=1e-3); ctc=torch.nn.CTCLoss(zero_infinity=True)
    t0=time.time(); k=0; ok=[]; mark=0
    for x,y,l,ts in DataLoader(D(),batch_size=None,num_workers=int(os.environ.get('K','2')),prefetch_factor=6):
        q=(time.time()-t0)/60/MIN
        if q>=1: break
        for g in o.param_groups: g['lr']=2e-3*min(1,(k+1)/100)*(0.02+.98*(1+np.cos(np.pi*q))/2)
        out=n(x); lp=out.permute(2,0,1).log_softmax(2); loss=ctc(lp,y,torch.full((B,),lp.shape[0]),l)
        o.zero_grad(); loss.backward(); torch.nn.utils.clip_grad_norm_(n.parameters(),5); o.step(); k+=1
        if EASY.value and (len(sys.argv)>2 or loss.item()<.5): EASY.value=0; print('all of it from step',k,flush=True)
        if k%25==0: ok+=[decode(out[i].detach())[0]==ts[i] for i in range(B)]
        if time.time()-t0>mark:
            mark+=60; n.eval()
            with torch.no_grad(): rd=[(t,)+decode(n(torch.from_numpy(norm(np.asarray(i,np.float32)/255))[None,None])[0]) for t,i in rows()]
            n.train(); print(f'{(time.time()-t0)/60:.1f} min, step {k}, loss {loss.item():.2f}, made-up lines right {np.mean(ok[-960:] or [0]):.0%}, test {sum(a==b for a,b,_ in rd)}/{len(rd)}',[b for _,b,_ in rd],flush=True); torch.save(n.state_dict(),'net.pt')
    torch.save(n.state_dict(),'net.pt'); print('done')

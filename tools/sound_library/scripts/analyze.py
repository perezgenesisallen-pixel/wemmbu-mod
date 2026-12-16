import numpy as np, json, scipy.io.wavfile as w, scipy.signal as sg
sr,x=w.read('mono.wav'); x=x.astype(np.float32)/32768
segs=json.load(open('segs.json'))
hop=441
env=np.sqrt(np.convolve(x**2,np.ones(hop)/hop,'same')[::hop]+1e-12)
db=20*np.log10(env)
events=[]
for a,b in segs:
    ia,ib=int(a*100),int(b*100)
    cuts=[ia]
    last=ia
    for i in range(ia+8,ib-5):
        if i-last<40: continue
        mn=db[i-8:i-1].min()
        if db[i]-mn>=12 and db[i]>db[i-1] and db[i]>-38:
            # find true onset: walk back to local min
            j=i
            while j>last and db[j-1]<db[j]: j-=1
            cuts.append(j); last=j
    cuts.append(ib)
    for c0,c1 in zip(cuts[:-1],cuts[1:]):
        if (c1-c0)>=15: events.append((c0/100,c1/100))
print(len(events))
out=[]
for k,(a,b) in enumerate(events):
    s=x[int(a*sr):int(b*sr)]
    n=len(s); 
    pk=np.abs(s).max(); rms=np.sqrt((s**2).mean())
    S=np.abs(np.fft.rfft(s*np.hanning(n)))
    f=np.fft.rfftfreq(n,1/sr); P=S**2+1e-12
    cen=(f*P).sum()/P.sum()
    low=P[f<200].sum()/P.sum(); mid=P[(f>=200)&(f<2000)].sum()/P.sum(); hi=P[f>=2000].sum()/P.sum()
    flat=np.exp(np.log(P[(f>80)&(f<8000)]).mean())/P[(f>80)&(f<8000)].mean()
    e=env[int(a*100):int(b*100)]
    att=(np.argmax(e))*0.01
    out.append(dict(id=k,start=round(a,2),end=round(b,2),dur=round(b-a,2),peak_db=round(float(20*np.log10(pk+1e-9)),1),rms_db=round(float(20*np.log10(rms+1e-9)),1),centroid=int(cen),low=round(float(low),2),mid=round(float(mid),2),high=round(float(hi),2),flat=round(float(flat),3),attack_s=round(float(att),2),peak_at=round(att/(b-a),2)))
json.dump(out,open('events.json','w'))
import collections
print(np.percentile([o['dur'] for o in out],[10,50,90]))
for o in out[:12]: print(o)

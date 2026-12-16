import json, numpy as np, scipy.io.wavfile as w, scipy.signal as sg, subprocess, os, csv
rng=np.random.default_rng(7)
sr,mono=w.read('mono.wav'); mono=mono.astype(np.float32)/32768
_,full=w.read('full.wav'); full=full.astype(np.float32)/32768
ev=json.load(open('events.json'))
def cl(o):
    c,d,fl,at,pk=o['centroid'],o['dur'],o['flat'],o['attack_s'],o['peak_db']
    if pk<-32: return 'ambience_quiet'
    if fl<0.01 and d>=1.0 and 300<=c<1800: return 'tonal_voice_or_creak'
    if c>=1000 and d<=1.6: return 'bright_shot_zap'
    if c>=1000: return 'bright_burst_laser'
    if c>=300 and at/ max(d,.01)>0.4 and d>=1.0: return 'rising_charge_whoosh'
    if c>=300: return 'mid_hit_or_warp'
    if at<0.12: return 'deep_impact'
    return 'sub_rumble_drone'
for o in ev: o['class']=cl(o)
clip=lambda o,m=mono: m[int(o['start']*sr):int(o['end']*sr)].copy()
def fade(x,i=0.005,o=0.03):
    x=x.copy(); a=int(i*sr); b=int(o*sr)
    a=min(a,len(x)//2); b=min(b,len(x)//2)
    x[:a]*=np.linspace(0,1,a); x[len(x)-b:]*=np.linspace(1,0,b); return x
def pitch(x,f): # speed change; f<1 lower+longer
    from math import gcd
    n=int(round(f*1000)); return sg.resample_poly(x,1000,n).astype(np.float32)
def lp(x,fc,o=4): return sg.sosfilt(sg.butter(o,fc,'low',fs=sr,output='sos'),x).astype(np.float32)
def hp(x,fc,o=4): return sg.sosfilt(sg.butter(o,fc,'high',fs=sr,output='sos'),x).astype(np.float32)
def norm(x,pk=0.89):
    m=np.abs(x).max(); return x*(pk/m) if m>0 else x
def mix(layers,length=None):
    L=length or max(int(off*sr)+len(s) for s,off,g in layers)
    out=np.zeros(L,np.float32)
    for s,off,g in layers:
        i=int(off*sr); s=s[:max(0,L-i)]; out[i:i+len(s)]+=s*g
    return out
def soft(x,d=1.5): return np.tanh(x*d)/np.tanh(d)
def trimsil(x,th=-50):
    e=np.abs(x); idx=np.where(e>10**(th/20))[0]
    return x[idx[0]:idx[-1]+1] if len(idx) else x
def loopify(x,xf=0.5):
    n=int(xf*sr); a=x[:-n].copy(); t=x[-n:]; a[:n]=a[:n]*np.linspace(0,1,n)+t*np.linspace(1,0,n); return a
by={}
for o in ev: by.setdefault(o['class'],[]).append(o)
def pick(c,k=0,key=None,flt=None):
    L=[o for o in by.get(c,[]) if (flt is None or flt(o))]
    L.sort(key=key or (lambda o:-o['peak_db'])); return L[k%len(L)]
used={}
lib={} # name -> (audio, category, recipe)
def add(name,cat,x,recipe,looped=False):
    x=norm(trimsil(x)) if not looped else norm(x, 0.3 if name.startswith('idle') else 0.8 if name.startswith('chase_loop') else 0.89)
    lib[name]=(x,cat,recipe,looped)
def src(o): return f"#{o['id']}({o['start']:.2f}-{o['end']:.2f}s)"
imp=sorted(by['deep_impact'],key=lambda o:-o['peak_db'])
imp_s=[o for o in imp if 0.4<=o['dur']<=1.6]
imp_l=[o for o in imp if 1.6<o['dur']<=5]
rum=[o for o in by['sub_rumble_drone'] if o['dur']>=3]
mid=[o for o in by['mid_hit_or_warp']]
ton=by['tonal_voice_or_creak']; ch=by['rising_charge_whoosh']
shot=by['bright_shot_zap']; burst=by['bright_burst_laser']
print({k:len(v) for k,v in by.items()})
# IDLE: pitched-down tonal/rumble beds, loopable, quiet
for i in range(4):
    r=rum[(i*3)%len(rum)]; s=clip(r)[:int(8*sr)]
    t=ton[i%len(ton)] if ton else None
    base=lp(pitch(s,0.9),500)
    layers=[(base,0,1.0)]
    if t: layers.append((lp(pitch(clip(t),0.75),900)[:int(6*sr)],rng.uniform(0.5,2),0.35))
    x=mix(layers); x=loopify(x[:int(8*sr)] if len(x)>8*sr else x,0.6)
    add(f'idle_{i+1}','Idle',x*0.5,f"low-passed sub bed {src(r)}"+(f" + creak/tone {src(t)} pitch 0.75" if t else ''),True)
# WALKING: heavy steps
for i in range(6):
    o=imp_s[(i*2)%len(imp_s)]; s=fade(clip(o)[:int(0.9*sr)],0.003,0.15)
    f=rng.uniform(0.7,0.95); b=lp(pitch(s,f),400)
    top=hp(s,900)*0.25 if True else 0
    thud=lp(b,120)*0.8
    x=mix([(b,0,1.0),(top[:len(b)],0.01,0.4),(thud,0.0,0.6)],len(b)); x=soft(x,1.8)
    add(f'step_{i+1}','Walking',x,f"impact {src(o)} pitch {f:.2f}, lowpass 400 Hz + debris top + sub thud")
# CHASING: pounding loop + growl
for i in range(3):
    r=rum[(i+1)%len(rum)]; base=lp(clip(r)[:int(6*sr)],300)
    layers=[(base,0,0.5)]
    for k in range(8):
        o=imp_s[(i*3+k)%len(imp_s)]
        layers.append((lp(pitch(fade(clip(o)[:int(0.7*sr)]),0.8),350),k*0.72,0.9 if k%2==0 else 0.65))
    x=mix(layers,int(5.76*sr)); x=loopify(soft(x,1.4),0.3)
    add(f'chase_loop_{i+1}','Chasing',x,f"stomp cadence 0.72 s from {len(layers)-1} impacts over sub bed {src(r)}",True)
for i in range(3):
    t=ton[(i+2)%len(ton)]; s=clip(t)[:int(4*sr)]
    x=soft(lp(pitch(s,0.8),2500)*2,2.0)
    add(f'chase_growl_{i+1}','Chasing',fade(x,0.02,0.3),f"tonal source {src(t)} pitch 0.8, saturated")
# WEAPON ATTACKS: swing whoosh + impact
sw=ch+[o for o in mid if o['dur']>=0.8]
for i in range(5):
    w1=sw[i%len(sw)]; s=clip(w1)[:int(1.2*sr)]
    o=imp_s[(i+1)%len(imp_s)]; hit=clip(o)[:int(1.0*sr)]
    whoosh=fade(hp(pitch(s,1.1),150)*1.0,0.05,0.25)
    x=mix([(whoosh,0,0.7),(lp(fade(hit),600),min(0.45,len(whoosh)/sr*0.6),1.0)]); 
    add(f'weapon_swing_hit_{i+1}','Weapon attacks',soft(x,1.6),f"whoosh {src(w1)} + hit {src(o)} at 0.45 s")
for i in range(3):
    o=imp_s[(i+9)%len(imp_s)]; s=fade(clip(o)[:int(1.1*sr)],0.002,0.2)
    sh=shot[i%len(shot)]
    x=mix([(lp(s,700),0,1.0),(fade(clip(sh)[:int(0.5*sr)],0.002,0.1),0,0.5)])
    add(f'weapon_flail_crack_{i+1}','Weapon attacks',soft(x,1.7),f"impact {src(o)} + bright crack {src(sh)}")
# HEAVY IMPACTS
for i in range(6):
    o=(imp_l if i%2 else imp_s)[(i)%len(imp_l if i%2 else imp_s)]
    s=fade(clip(o)[:int(3.5*sr)],0.002,0.4)
    f=rng.uniform(0.6,0.85)
    sub=lp(pitch(s,f),90)*1.2
    deb=hp(s,2000)*0.5 if np.abs(hp(s,2000)).max()>0 else 0
    x=mix([(pitch(s,f),0,1.0),(sub,0,0.6)] + ([(deb[:len(s)],0.02,0.4)] if not np.isscalar(deb) else []))
    add(f'impact_heavy_{i+1}','Heavy impacts',soft(x,1.7),f"impact {src(o)} pitch {f:.2f} + sub layer + debris top")
# DAMAGE REACTIONS: short tonal/mid
sh_m=[o for o in mid+ton if o['dur']<=2.5]
for i in range(5):
    o=sh_m[i*2%len(sh_m)]; s=clip(o)[:int(1.4*sr)]
    f=[0.9,0.8,0.85,0.95,0.75][i]
    x=lp(pitch(s,f),3000); b=lp(imp_s[(i)%len(imp_s)] and fade(clip(imp_s[i%len(imp_s)])[:int(0.5*sr)]),400)
    x=mix([(x,0.03,1.0),(b,0,0.6)])
    add(f'hurt_{i+1}','Damage reactions',soft(fade(x,0.003,0.2),1.5),f"voice/mid {src(o)} pitch {f} + thump")
# AWAKENING
for i in range(2):
    ca=ch[i%len(ch)]; t=ton[(i+1)%len(ton)]; r=rum[(i+2)%len(rum)]
    L=int(9*sr)
    rise=pitch(clip(ca)[:int(5*sr)],0.8)
    env=np.linspace(0,1,L)**2
    bed=np.resize(lp(clip(r)[:int(8*sr)],400),L)*np.linspace(0.2,1,L)
    crk=lp(pitch(clip(t)[:int(5*sr)],0.7),1200)
    x=mix([(bed,0,0.8),(rise,2.0,0.8),(crk,0.5,0.5),(fade(clip(imp_l[i])[:int(3*sr)]),5.5,1.0)],L)
    add(f'awaken_{i+1}','Awakening',soft(fade(x,0.1,1.0),1.4),f"sub bed {src(r)} + rise {src(ca)} + creak {src(t)} + impact {src(imp_l[i])} @5.5 s")
# BERSERKER TRANSFORMATION
for i in range(2):
    ca=ch[(i+2)%len(ch)]; r=rum[(i+4)%len(rum)]; t=ton[(i+3)%len(ton)]
    L=int(7*sr)
    x=mix([(np.resize(lp(clip(r)[:int(6*sr)],500),L)*np.linspace(0.3,1,L),0,0.9),
           (pitch(clip(ca)[:int(5*sr)],0.75),0.3,0.8),
           (soft(lp(pitch(clip(t)[:int(4*sr)],0.6),2500)*2,2),1.5,0.7),
           (fade(clip(imp_l[i+2])[:int(3.5*sr)]),3.0,1.1),(fade(clip(imp_l[i+3])[:int(3.5*sr)]),3.5,0.9)],L)
    add(f'berserker_transform_{i+1}','Berserker transformation',soft(fade(x,0.05,0.8),1.4),f"rumble {src(r)} + charge {src(ca)} + growl {src(t)} + 2 impacts")
# BERSERKER SCREAM (new, user's own scream untouched)
for i in range(3):
    t=sorted(ton+mid,key=lambda o:-o['dur']*(o['peak_db']+40))[i*2]
    s=clip(t)[:int(6*sr)]; f=[0.7,0.8,0.6][i]
    x=soft(lp(pitch(s,f),3500)*3,2.5)
    x=mix([(x,0,1.0),(lp(pitch(s,f*0.5),400)[:len(x)],0,0.5)],len(x))
    add(f'berserker_scream_{i+1}','Berserker screaming',fade(x,0.02,0.5),f"source {src(t)} pitch {f}, heavy saturation + octave-down layer")
# SPECIAL ABILITIES
names=['warp','teleport','charge_blaster','laser_burst','shockwave','orb_throw']
for i,nm in enumerate(names):
    if nm in('laser_burst','orb_throw'):
        a=burst[i%len(burst)]; b=shot[i%len(shot)]
        x=mix([(fade(clip(a)[:int(2.5*sr)],0.01,0.3),0,0.8),(fade(clip(b)[:int(1*sr)]),0.1,0.6)])
        rec=f"{src(a)} + {src(b)}"
    elif nm=='shockwave':
        a=imp_l[5]; b=ch[0]
        x=mix([(pitch(fade(clip(a)[:int(3*sr)]),0.75),0.4,1.0),(clip(b)[:int(1.5*sr)],0,0.6)]); rec=f"{src(a)} + {src(b)}"
    else:
        a=(ch+mid)[(i*2)%len(ch+mid)]; b=(ch+mid)[(i*2+1)%len(ch+mid)]
        x=mix([(fade(clip(a)[:int(3*sr)],0.02,0.4),0,0.9),(fade(pitch(clip(b)[:int(3*sr)],1.2),0.02,0.4),0.1,0.5)]); rec=f"{src(a)} + {src(b)} (pitch 1.2)"
    add(f'ability_{nm}','Special abilities',soft(x,1.4),rec)
# write
out='lib_out'; os.makedirs(out+'/library',exist_ok=True); os.makedirs(out+'/raw_events',exist_ok=True)
rows=[]
for n,(x,cat,rec,lo) in lib.items():
    p=f'{out}/library/{n}.wav'; w.write(p,sr,(np.clip(x,-1,1)*32767).astype(np.int16))
    folder=cat.replace(' ','_').lower()
    os.makedirs(f'{out}/library/{folder}',exist_ok=True)
    subprocess.run(['ffmpeg','-y','-loglevel','error','-i',p,'-ac','1','-ar','44100','-c:a','libvorbis','-q:a','5',f'{out}/library/{folder}/{n}.ogg'],check=True); os.remove(p)
    pk=20*np.log10(np.abs(x).max()+1e-9); rms=20*np.log10(np.sqrt((x**2).mean())+1e-9)
    rows.append([n+'.ogg',cat,round(len(x)/sr,2),round(float(pk),1),round(float(rms),1),'loop' if lo else 'one-shot',rec])
with open(out+'/library_catalog.csv','w',newline='') as f:
    cw=csv.writer(f); cw.writerow(['file','category','duration_s','peak_dBFS','rms_dBFS','type','recipe (source event ids = events_catalog.csv)']); cw.writerows(rows)
# raw events
with open(out+'/events_catalog.csv','w',newline='') as f:
    cw=csv.writer(f); cw.writerow(['id','start_s','end_s','dur_s','peak_dBFS','centroid_Hz','low<200Hz','tonal(flatness)','attack_s','measured_class','suggested_mod_use','clip_file'])
    use={'deep_impact':'Heavy impacts / footsteps / flail slam','sub_rumble_drone':'Idle / awakening bed / chase bed','tonal_voice_or_creak':'Berserker scream / damage reaction / creak','bright_shot_zap':'Weapon attack crack / special ability','bright_burst_laser':'Special ability (laser/burst)','rising_charge_whoosh':'Awakening / transformation rise / charge ability','mid_hit_or_warp':'Warp/teleport ability / damage reaction','ambience_quiet':'Ambient layer only'}
    for o in ev:
        fn=f"raw_events/ev{o['id']:03d}_{o['start']:.2f}s_{o['class']}.ogg"
        s=fade(clip(o,full[:,0]*0+ (full[:,0]+full[:,1])/2),0.002,0.01)
        p='/tmp/snd/_t.wav'; w.write(p,sr,(np.clip(s,-1,1)*32767).astype(np.int16))
        subprocess.run(['ffmpeg','-y','-loglevel','error','-i',p,'-c:a','libvorbis','-q:a','5',f'{out}/{fn}'],check=True)
        cw.writerow([o['id'],o['start'],o['end'],o['dur'],o['peak_db'],o['centroid'],o['low'],o['flat'],o['attack_s'],o['class'],use[o['class']],fn])
print(len(lib),'library sounds')
for r in rows: print(r[:6])

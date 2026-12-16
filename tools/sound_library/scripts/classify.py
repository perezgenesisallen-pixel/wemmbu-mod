import json, numpy as np
ev=json.load(open('events.json'))
def cls(o):
    d,low,mid,hi,c,fl,pa,pk=o['dur'],o['low'],o['mid'],o['high'],o['centroid'],o['flat'],o['peak_at'],o['peak_db']
    if pk<-32: return 'quiet_ambience'
    if fl<0.01 and mid>0.8 and d>=1.2 and hi<0.1: return 'tonal_vocal_or_creak' 
    if low>=0.4 and d<=4.5 and o['attack_s']<0.15: return 'heavy_impact'
    if low>=0.4: return 'low_rumble'
    if hi>=0.3 and d<=1.6: return 'weapon_shot_or_zap'
    if hi>=0.3: return 'laser_or_noise_burst'
    if pa>0.45 and d>=1.0: return 'rising_whoosh_or_charge'
    if d<1.0: return 'short_hit'
    return 'mid_sweep_or_warp'
for o in ev: o['class']=cls(o)
import collections
print(collections.Counter(o['class'] for o in ev))
json.dump(ev,open('events_c.json','w'))

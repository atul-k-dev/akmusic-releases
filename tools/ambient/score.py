from pathlib import Path
import numpy as np, scipy.signal as dsp, json, soundfile as sf
from functools import lru_cache
import os
os.chdir(Path(__file__).resolve().parent)
SR=32000
R=np.random.default_rng(3729)
source=json.load(open('samples.json'))
notes={}
for name in source:
    if name.startswith("susvib"): tag, hz="cello",dict(G1=98,D2=146.83,A2=220,C3=261.63)[name.split('_')[1]]
    elif name.startswith("KSHarp"): tag,hz="harp",dict(A2=110,C3=130.81,G3=196,D4=293.66,A4=440)[name.split('_')[1]]
    elif name.startswith("LLVln"):tag,hz="violin",dict(A3=220,C4=261.63,G4=392)[name.split('_')[2]]
    elif name.startswith("LDF"):tag,hz="flute",dict(A3=440,C3=261.63,E4=659.25)[name.split('_')[2]]
    elif name.startswith("Marimba"):tag,hz='marimba',dict(B2=246.94,C4=523.25,F3=349.23)[name.split('_')[3]]
    elif name.startswith('glock'):tag,hz="bells",1053 if 'C5' in name else 788
    elif name.startswith('GPiano'):tag,hz="grand",dict(zip(['A#2','A#3','C3','C4','D3','D4','E3','E4'],[233,466,261.63,523.25,293.66,587.33,329.63,659.25]))[name.split('_')[2]]
    elif name.startswith('FMPiano'):tag,hz='keys',dict(C2=65.41,C3=130.81,C4=261.63)[name.split('_')[1]]
    elif name.startswith("Mbira"):tag,hz='kalimba',dict(A4=861,B3=493,F=370)[name.split('_')[3].split('#')[0]]
    else:continue
    notes.setdefault(tag,[]).append((hz,name))
def low(x,f):return dsp.sosfilt(dsp.butter(2,f,fs=SR,output='sos'),x)
@lru_cache(None)
def sample(name):
    x,s=sf.read(name,always_2d=True)
    x=x.mean(axis=1);x=x[np.argmax(abs(x)>.015*max(abs(x))):]
    return x/(.0001+np.sqrt(np.mean(x[:s]**2))),s
def begin(bpm,bars=12):
    global y,B,n,used
    B=60/bpm
    n=round(SR*B*4*bars)
    y=np.zeros(n)
    used=set()
def add(t,x,v):
    a=round(t*SR)%n;k=min(n-a,len(x))
    y[a:a+k]+=v*x[:k]
    if k<len(x):y[:len(x)-k]+=v*x[k:]
def tone(inst,m,t,length,v):
    hz=440*2**((m-69)/12)
    dur=length*B
    ts=np.arange(round(dur*SR))/SR;w=ts*hz*2*np.pi
    attack=.005;release=min(.48,dur*.38)
    if inst in ('bass','synth','pads'):
        if inst=='bass':
            x=(np.sin(w)+.23*np.sin(2*w)+.12*np.sin(3*w))*np.exp(-1.6*ts);attack=.03
        elif inst=='pads':
            x=(np.sin(w)+.47*np.sin(1.003*w)+.21*np.sin(2.004*w)+.14*np.sin(3*w))*np.sin(np.pi*ts/dur)**1.3
        else:
            x=np.sin(w+.6*np.sin(w*2.002)*np.exp(-1.9*ts))*np.exp(-ts*.88)+.23*np.sin(w*1.004)*np.exp(-ts*1.1)
            attack=.09
    else:
        origin,name=min(notes['bells' if inst=='box' else inst],key=lambda a:abs(np.log2(a[0]/hz)))
        used.add(name)
        x,s=sample(name);x=np.interp(ts*s*hz/origin,np.arange(len(x)),x,right=0)
        if inst in ('flute','violin','cello'):
            attack=.32;release=.62;x=low(x,1550)
        if inst=='box':x=x*np.exp(-ts*4.8)
        if inst in ('bells','kalimba','box'):x=low(x,2800)
    x*=np.minimum(1,ts/attack)*np.minimum(1,(dur-ts)/release)
    add(t*B,x,v)
manifest={}
def finish(key,bpm,tonic,room=.16,lp=7200):
    z=low(y,lp)
    impulse=R.normal(size=SR*3)*np.exp(-np.arange(SR*3)/SR*2.9)
    impulse[:1550]=0;impulse/=np.linalg.norm(impulse)
    wet=dsp.fftconvolve(z,impulse)
    wet[:len(wet)-n]+=wet[n:]
    z=z+room*wet[:n]
    sf.write(key+'.render.wav',.84*z/max(abs(z)),SR,subtype='PCM_24')
    manifest[key]=dict(bpm=bpm,key=tonic,inputs=[source[k] for k in sorted(used)])
    print(key,flush=True)
# Original short phrases. The voices leave space for field recordings and each other.
for inst,bpm,base,mel in [
('harp',68,48,[0,7,16,19,14,9,4,7, 5,12,16,21,19,12,9,4]),
('kalimba',72,60,[16,9,7,4,0,7,9,14, 12,7,4,2,9,4,0,2]),
('marimba',62,48,[12,19,16,14,21,19,9,7, 5,16,17,12,9,14,7,4]),
('flute',56,60,[4,7,9,7,2,0, 9,12,16,14,7,4]),
('violin',54,60,[2,4,7,9,0,4, 7,9,12,9,4,2]),
('cello',52,48,[0,7,4,2,-3,4, -5,2,4,0,-3,-5]),
('grand',60,48,[0,7,11,16,19,14,11,7, -3,4,7,12,16,14,7,4]),
('keys',64,48,[-3,4,7,14,12,7,4,0, 2,9,12,17,16,12,9,7]),
('bells',52,72,[7,4,2,9,7,0, 4,2,7,12,9,4]),
('box',74,72,[0,4,9,7,2,7,4,2, -3,0,4,7,9,4,2,0]),
('synth',66,60,[0,7,9,14,16,9,7,2, -3,4,7,12,9,4,0,2]),
('pads',55,48,[0,7,14,4, -3,4,12,7, 5,12,19,9, 2,9,16,7])]:
    begin(bpm,8)
    if inst=='pads':
        for j,m in enumerate(mel):tone(inst,base+m,j//4*8+(j%4)*.65,10,.6-(j%4)*.08)
    elif len(mel)==12:
        for j,m in enumerate(mel):tone(inst,base+m,[0,2.5,6,8,12,14][j%6]+16*(j//6),[2.65,3,2,3.6,1.95,2.25][j%6],R.uniform(.52,.8))
    else:
        for j in range(32):
            step=j%8; m=mel[j%16]
            if j>=16 and step in (3,6):m=mel[(j+2)%16]
            t=(j//8)*8+[0,1.45,2,2.52,4,5,6.5,7][step]
            if inst in ('grand','keys') and step==0:tone(inst,base+m-12,t,5,.47)
            tone(inst,base+m,t,2.7 if inst!='box' else 1.3,[.74,.4,.5,.38,.56,.45,.44,.28][step])
    finish(inst,bpm,'C major',.32,5200)
def kit(t,kind,v):
    ts=np.arange(SR//2)/SR; hiss=R.normal(size=len(ts))
    if kind=='k':x=np.sin(2*np.pi*(51*ts+1.7*(1-np.exp(-ts*48))))*np.exp(-ts*11)
    elif kind=='s':x=(low(hiss,5400)*.65+np.sin(2*np.pi*174*ts)*.27)*np.exp(-ts*20)
    else:x=(hiss-low(hiss,5600))*np.exp(-ts*62)
    add(t*B,x*np.minimum(ts*650,1)*np.minimum((.5-ts)*45,1),v)
for key,bpm,base,tonic,inst,lead,seq,motif,groove in [
 ('paper',76,48,'C major','keys','grand',[0,5,2,-3],[19,16,14,9,7,11,14,16],0),
 ('indigo',70,45,'A minor','grand','harp',[0,-4,3,-2],[12,19,15,10,12,7,5,3],1),
 ('platform',82,50,'D minor','synth','keys',[0,5,3,-2],[7,10,14,15,12,7,10,5],2),
 ('porch',74,43,'G major','harp','marimba',[0,5,-3,2],[16,14,9,11,7,12,19,16],3),
 ('margin',68,48,'C major','grand','flute',[5,4,2,0],[16,14,12,9,14,7,9,12],4),
 ('tide',78,46,'B♭ major','keys','synth',[0,-3,5,7],[11,7,14,16,19,16,12,9],5)]:
    begin(bpm,12)
    minor='minor' in tonic
    for bar in range(12):
        t=bar*4;root=seq[bar%4]
        quality=([0,2,5] if minor else [2,4,9])
        third=3 if root%12 in quality else 4
        seventh=11 if root%12 in ([3,8] if minor else [0,5]) else 10
        for j,k in enumerate([0,7,third+12,seventh,14]):
            tone(inst,base+root+k,t+.03*j+(.5 if (bar+groove)%4==2 else 0),3.8,[.21,.12,.14,.135,.075][j])
        tone('bass',base+root-12,t,2.6,.82)
        tone('bass',base+root-5,t+2.63,1.24,.49)
        for beat in [[0,1.62,2.5],[0,2.55],[0,.8,2.03],[0,1.53,2.76],[0,2],[0,2.52,3.53]][groove]:
            kit(t+beat,'k',1.05 if beat==0 else .73)
        for beat in (1.04,3.035):kit(t+beat,'s',.69)
        for q in range(8):
            if (bar+q+groove)%9!=0:kit(t+q*.5+.067*(q%2)+R.uniform(0,.016),'h',R.uniform(.06,.13))
        if bar%4!=3:
            for j,off in enumerate([[.54,1.04,3.06],[0,1.55,2.62],[.1,2.0,3.55]][(bar+groove)%3]):
                m=motif[(bar*2+j+bar//4)%8]
                tone(lead,base+m,t+off,1.8 if lead!='flute' else 1.32,[.19,.126,.155][j])
        elif bar==7:tone(lead,base+motif[-1],t+2.5,2,.13)
    finish(key,bpm,tonic,.12,6300)
for i,key in enumerate(['white','pink','brown','static','air','hum','orbit','drone']):
    begin(60,6)
    freq=np.fft.rfftfreq(n,1/SR)
    power=[0,.5,1,.18,.56,1,.8,1][i]
    spec= np.fft.rfft(R.normal(size=n))*np.maximum(38,freq)**-power
    spec*=1/(1+([55,30,35,1050,300,45,60,32][i]/np.maximum(.1,freq))**4)
    y=np.fft.irfft(spec); y/=y.std()
    if i>=5:
        y*=.24
        for j,f in enumerate([[61,122,183],[110,165,220,330,495],[55,82.5,110]][i-5]):
            t=np.arange(n)/SR
            y+=(1+.22*np.cos(2*np.pi*t*(j+1)/24))*np.sin(2*np.pi*f*t+.45*np.sin(2*np.pi*t/12))/(1+j*.58)
    if i==4:y*=1+.14*np.sin(2*np.pi*np.arange(n)/n*3)
    finish(key,None,None,0,[13000,12500,9200,6600,2800,200,720,185][i])
json.dump(manifest,open('renders.json','w'),indent=2)
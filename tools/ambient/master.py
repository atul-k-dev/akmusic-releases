"""Master a local CC0 recording for the Android catalog. No network access.

python master.py input.mp3 output.ogg track|bed|instrument
Requires FFmpeg (libopus), numpy, scipy and pyloudnorm.
"""
import hashlib
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
import pyloudnorm as pyln
from scipy.ndimage import maximum_filter1d, uniform_filter1d
from scipy.signal import butter, sosfilt

RATE = 48000
METER = pyln.Meter(RATE)


def decode(path):
    audio = subprocess.check_output([
        'ffmpeg', '-nostdin', '-loglevel', 'error', '-i', str(path),
        '-vn', '-ar', str(RATE), '-ac', '2', '-f', 'f32le', '-',
    ])
    return np.frombuffer(audio, np.float32).reshape(-1, 2).copy()


def trim(audio):
    # Ignore encoder padding and extended silence beyond the natural decay.
    block = RATE // 100
    envelope = np.max(np.abs(audio[:len(audio)//block*block].reshape(-1, block*2)), axis=1)
    live = np.flatnonzero(envelope > max(envelope.max() * .002, 1e-6))
    if not len(live):
        raise ValueError("No signal")
    start = max(0, (int(live[0])-3)*block)
    end = min(len(audio), (int(live[-1])+12)*block)
    return audio[start:end], start


def bed(audio, length):
    # Prefer a stable section away from recorder handling at either end.
    margin = min(RATE * 2, len(audio)//18)
    width = min(len(audio)-margin*2, RATE*length)
    candidates = np.linspace(margin, len(audio)-margin-width, 24, dtype=int)
    window = RATE//4
    samples = audio[:len(audio)//window*window].reshape(-1, window*2)
    levels = 10*np.log10(np.mean(samples**2, axis=1) + 1e-12)

    def score(index):
        gains = levels[index//window:(index+width)//window]
        return gains.std() + abs(gains[0]-gains[-1])*.35 + abs(gains.mean()-np.median(levels))*.2

    start = int(min(candidates, key=score))
    data = audio[start:start+width]
    overlap = min(width//10, RATE*3)
    phase = np.linspace(0, np.pi/2, overlap, dtype=np.float32)[:, None]
    # Fold the beginning over the end. The loop boundary is now a contiguous
    # pair of samples from the same take, including the stereo phase.
    blend = data[-overlap:]*np.cos(phase) + data[:overlap]*np.sin(phase)
    return np.concatenate((data[overlap:-overlap], blend)), start, overlap


def normalize(audio, target):
    level = METER.integrated_loudness(audio)
    if not np.isfinite(level):
        raise ValueError('Insufficient audible signal')
    audio *= 10**((target-level)/20)
    # Stereo-linked lookahead. Wrap the filter so that the gain is continuous.
    peaks = np.max(np.abs(audio), axis=1)
    if peaks.max() > .48:
        hold = maximum_filter1d(peaks, size=RATE//10, mode='wrap')
        gain = .48/np.maximum(hold, .48)
        audio *= uniform_filter1d(gain, size=RATE//14, mode='wrap')[:, None]
    return audio


def master(src, dest, mode):
    audio, start = trim(decode(src))
    if len(audio) < RATE*12:
        raise ValueError("Too short")
    audio = sosfilt(butter(2, 27, 'high', fs=RATE, output='sos'), audio, axis=0).astype(np.float32)
    overlap = 0
    if mode == 'bed' or (mode == 'instrument' and len(audio) > RATE*115):
        audio, offset, overlap = bed(audio, 65 if mode == 'bed' else 92)
        start += offset
    elif mode in ('track', 'instrument'):
        # Preserve complete phrases and beats. Don't overlap two tempos.
        for end, duration in ((False, .006), (True, .07)):
            n = round(duration * RATE)
            side = audio[::-1] if end else audio
            side[:n] *= np.linspace(0, 1, n, dtype=np.float32)[:, None]
    else:
        raise ValueError(mode)
    normalize(audio, -24 if mode != 'instrument' else -23)
    bitrate = '96k' if mode == 'track' else '80k'
    for _ in range(3):
        subprocess.run([
            'ffmpeg', '-nostdin', '-loglevel', 'error', '-y',
            '-f', 'f32le', '-ar', str(RATE), '-ac', '2', '-i', '-',
            '-c:a', 'libopus', '-application', 'audio', '-b:a', bitrate,
            '-vbr', 'on', '-f', 'ogg', str(dest),
        ], input=audio.tobytes(), check=True)
        decoded = decode(dest)
        peak = np.max(np.abs(decoded))
        if peak <= .62:
            break
        audio *= .57/peak
    loudness = METER.integrated_loudness(decoded)
    if len(decoded) != len(audio) or peak > .62 or not -36 < loudness < -19:
        raise ValueError(f'Failed post-encode check: {src} ({peak}, {loudness})')
    data = Path(dest).read_bytes()
    ms = round(len(decoded)*1000/RATE)
    return dict(bytes=len(data), sha256=hashlib.sha256(data).hexdigest(),
                durationMs=ms, loopStartMs=0, loopEndMs=ms,
                sourceStartMs=round(start*1000/RATE), crossfadeMs=round(overlap*1000/RATE),
                lufs=round(float(loudness), 2), peakDb=round(float(20*np.log10(peak)), 2))


if __name__ == '__main__':
    print(json.dumps(master(*sys.argv[1:])))


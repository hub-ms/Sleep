"""폰에서 그대로 계산할 수 있는 BCG(C3) + 심박 스칼라(CH3) — 학습 피처를 앱 계산 방식에 맞춘다.

bcg.py 와 같은 알고리즘이되 두 가지만 다르다:
  1. 밤 단위로 계산한다(bid 기록은 여러 밤이 이어 붙어 있음 — 앱은 측정 한 번 = 한 밤만 본다).
  2. 힐베르트 변환을 2의 거듭제곱 길이로 0 패딩한 FFT 한 번으로 한다(폰 메모리·Kotlin radix-2 FFT 로 재현 가능).
CH3 = cardioresp.hr_scalars_from_c(C3) (품질 하위 절반 결측 → build_hr_scalars), 역시 밤 단위.
사용: python bcg_device.py <subjects 디렉터리>...
"""
import sys
from pathlib import Path

import numpy as np
from scipy import signal as sps

import bcg

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "experiments"))


def envelope_device(X, fs=bcg.FS):
    x = np.asarray(X[:, :, :3], dtype=np.float64).reshape(-1, 3)
    x = x - x.mean(axis=0)
    b = sps.sosfiltfilt(sps.butter(4, [4.0, 15.0], btype="band", fs=fs, output="sos"), x, axis=0)
    mag = np.sqrt((b ** 2).sum(axis=1))
    mag = mag - mag.mean()
    n = len(mag)
    N = 1 << int(np.ceil(np.log2(max(n, 2))))
    env = np.abs(sps.hilbert(mag, N=N))[:n]
    return sps.sosfiltfilt(sps.butter(2, [0.7, 3.0], btype="band", fs=fs, output="sos"), env)


def bcg_night(X):
    orig = bcg._envelope
    bcg._envelope = envelope_device
    try:
        return bcg.bcg_features(X)
    finally:
        bcg._envelope = orig


def cache_dir(d, force=False):
    from cardioresp import hr_scalars_from_c
    from lr_gate import night_bounds
    d = Path(d)
    done = 0
    for xf in sorted(d.glob("X_*.npy")):
        sid = xf.name[2:-4]
        out_c, out_ch = d / f"C3_{sid}.npy", d / f"CH3_{sid}.npy"
        if out_ch.exists() and not force:
            continue
        X = np.load(xf, mmap_mode="r")
        n = len(X)
        b = night_bounds(d, sid, n) if (d / f"S_{sid}.npy").exists() else [0, n]
        C = np.vstack([bcg_night(X[a:c]) for a, c in zip(b[:-1], b[1:])])
        CH = np.vstack([hr_scalars_from_c(C[a:c]) for a, c in zip(b[:-1], b[1:])])
        np.save(out_c, C.astype(np.float32))
        np.save(out_ch, CH.astype(np.float32))
        done += 1
        print(f"  {sid}: {n} 에포크, {len(b) - 1} 밤", flush=True)
    print(f"=== {d}: C3/CH3 {done}개 생성", flush=True)


if __name__ == "__main__":
    for d in sys.argv[1:]:
        cache_dir(d)

"""가속도 기반 심탄도(BCG) — 가속도 원신호에서 에포크별 심박·심박변이도를 추정한다.

왜(2026-11-30): bid 홀드아웃 오류의 48% 가 Light↔REM 혼동이고, REM 판별의 핵심은 심박 상승·불규칙성이다
(sleep_accel 에서 워치 심박을 넣으면 GBDT REM F1 0.28→0.58). 워치 없이 폰 가속도만으로 심박을 얻는 시도다.

절차(에포크 = 30초, 50Hz):
  1. 축별 4–15Hz 대역통과(4차 Butterworth, 영위상) — 심장 박출 진동(J파) 대역. 호흡(<1Hz)·큰 움직임 저주파 제거.
  2. 세 축 제곱합의 제곱근 → 크기 신호 → 포락선(|힐버트|) → 0.7–3Hz 대역통과(심박 기본 주파수 대역).
  3. 에포크 중심 HR_WIN 초 창의 정규화 자기상관에서 0.4–1.5초(40–150bpm) 범위 최대 봉우리 → HR, 봉우리 높이 = 품질.
  4. 같은 신호의 피크 간격으로 박동간격 RMSSD(초). 간격이 생리 범위를 벗어나면 버린다.
큰 움직임 에포크에서는 품질이 낮게 나온다 — 모델은 품질 열로 신뢰도를 판단한다.

출력 열: [bcg_hr, bcg_quality, bcg_rmssd, bcg_hr_rel]  (bcg_hr_rel = HR / 밤 품질가중 중앙값)
"""
import numpy as np
from scipy import signal as sps

FS = 50.0
EPOCH_SEC = 30
HR_WIN = 20.0              # 초. 에포크 중심으로 이 길이 창에서 주기를 찾는다
LAG_MIN, LAG_MAX = 0.4, 1.5
BCG_NAMES = ["bcg_hr", "bcg_quality", "bcg_rmssd", "bcg_hr_rel"]
N_BCG = len(BCG_NAMES)


def _envelope(X, fs=FS):
    """X (T, 1500, ≥3) → 밤 전체 심박 대역 포락선 1차원 신호."""
    x = np.asarray(X[:, :, :3], dtype=np.float64).reshape(-1, 3)
    x = x - x.mean(axis=0)
    sos = sps.butter(4, [4.0, 15.0], btype="band", fs=fs, output="sos")
    b = sps.sosfiltfilt(sos, x, axis=0)
    mag = np.sqrt((b ** 2).sum(axis=1))
    env = np.abs(sps.hilbert(mag - mag.mean()))
    sos2 = sps.butter(2, [0.7, 3.0], btype="band", fs=fs, output="sos")
    return sps.sosfiltfilt(sos2, env)


def bcg_features(X, fs=FS):
    """X (T, 1500, ≥3) g 단위 → (T, N_BCG) float32."""
    T = len(X)
    out = np.zeros((T, N_BCG), dtype=np.float32)
    if T == 0:
        return out
    e = _envelope(X, fs)
    spe = int(EPOCH_SEC * fs)
    half = int(HR_WIN * fs / 2)
    lo, hi = int(LAG_MIN * fs), int(LAG_MAX * fs)
    for i in range(T):
        c = i * spe + spe // 2
        seg = e[max(0, c - half): c + half]
        if len(seg) < hi * 3:
            continue
        seg = seg - seg.mean()
        den = float((seg ** 2).sum())
        if den <= 1e-20:
            continue
        ac = np.correlate(seg, seg, mode="full")[len(seg) - 1:] / den
        win = ac[lo:hi + 1]
        k = int(np.argmax(win))
        lag = (lo + k) / fs
        out[i, 0] = 60.0 / lag
        out[i, 1] = float(max(win[k], 0.0))
        # 박동간격 RMSSD: 같은 창에서 주기의 60% 이상 떨어진 피크
        pk, _ = sps.find_peaks(seg, distance=max(1, int(0.6 * lag * fs)))
        iv = np.diff(pk) / fs
        iv = iv[(iv >= LAG_MIN) & (iv <= LAG_MAX)]
        if len(iv) >= 3:
            out[i, 2] = float(np.sqrt(np.mean(np.diff(iv) ** 2)))
    q = out[:, 1]
    good = q > np.quantile(q, 0.5) if T > 1 else q > 0
    ref = float(np.median(out[good, 0])) if good.any() else 0.0
    if ref > 0:
        out[:, 3] = out[:, 0] / ref
    return out


def cache_dir(d, force=False):
    """subjects 디렉터리의 X_*.npy 마다 C_*.npy(에포크 × N_BCG) 를 만든다. 피험자 하나씩(메모리 피크 = 한 밤)."""
    from pathlib import Path
    done = 0
    for xf in sorted(Path(d).glob("X_*.npy")):
        cf = xf.with_name("C_" + xf.name[2:])
        if cf.exists() and not force:
            continue
        X = np.load(xf, mmap_mode="r")
        np.save(cf, bcg_features(X))
        done += 1
        print(f"  {xf.name[2:-4]}: {len(X)} 에포크", flush=True)
    print(f"=== {d}: BCG {done}개 생성")


if __name__ == "__main__":
    import sys
    for d in sys.argv[1:]:
        cache_dir(d)

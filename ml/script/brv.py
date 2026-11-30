"""호흡 변이도(BRV) 확장 피처 — 가속도 원신호의 호흡 파형에서 1·3·5분 창의 호흡 불규칙성을 잰다.

왜(2026-11-30): REM 은 호흡이 빨라지고 불규칙해진다. 기존 호흡 6열은 60초 창 통계뿐이라, Light↔REM 혼동
(bid 홀드아웃 오류의 48%)을 겨냥해 더 긴 창의 간격 변이·진폭 변이·호흡수 변화·멈춤을 더한다.

절차(축별 → 에포크마다 60초 대역 전력비가 가장 높은 축의 값):
  50Hz → 8Hz 데시메이션(resample_poly) → 0.1–0.6Hz 대역통과(인과, preprocess 와 같은 필터) →
  밤 전체에서 호흡 피크(간격 ≥ 1/0.6초, 현저성 ≥ 60초 이동 표준편차의 0.25배) →
  에포크 끝 시각 기준 과거 w 초(60/180/300)에 들어간 호흡 간격·진폭으로 통계.

출력 12열:
  cv60, rmssd60, ampcv60, cv180, rmssd180, ampcv180, cv300, rmssd300, ampcv300,
  rate_change60(직전 60초 대비 호흡수 변화율), pauses300(과거 5분 중 10초 이상 간격 수), spec_ent60(대역 스펙트럼 엔트로피)
"""
import numpy as np
from scipy import signal as sps

FS = 50.0
FS_D = 8.0
EPOCH_SEC = 30
WINS = (60, 180, 300)
BRV_NAMES = [f"{k}{w}" for w in WINS for k in ("cv", "rmssd", "ampcv")] + ["rate_change60", "pauses300", "spec_ent60"]
N_BRV = len(BRV_NAMES)


def _axis_series(x):
    """한 축 50Hz 신호 → (8Hz 원신호, 대역통과 신호)."""
    x = x - x.mean()
    d = sps.resample_poly(x, 4, 25)
    nyq = FS_D / 2
    sos = sps.butter(4, [0.1 / nyq, 0.6 / nyq], btype="band", output="sos")
    return d, sps.sosfilt(sos, d - d.mean())


def _axis_features(band, raw, n_ep):
    out = np.zeros((n_ep, N_BRV), dtype=np.float32)
    qual = np.zeros(n_ep, dtype=np.float32)
    w60 = int(60 * FS_D)
    # 60초 이동 표준편차로 현저성 기준을 국소화한다(밤 전체 std 하나면 움직임 구간이 기준을 망친다).
    roll = np.sqrt(np.convolve(band ** 2, np.ones(w60) / w60, mode="same"))
    peaks, _ = sps.find_peaks(band, distance=int(FS_D / 0.6))
    if len(peaks) > 2:
        prom = sps.peak_prominences(band, peaks)[0]
        peaks = peaks[prom >= 0.25 * roll[peaks]]
    t = peaks / FS_D
    amp = band[peaks] if len(peaks) else np.zeros(0)
    iv = np.diff(t)
    t_iv = t[1:]
    for i in range(n_ep):
        end = (i + 1) * EPOCH_SEC
        e = int(end * FS_D)
        if e > len(band):
            break
        seg_b = band[max(0, e - w60):e]
        seg_r = raw[max(0, e - w60):e]
        tot = float(((seg_r - seg_r.mean()) ** 2).sum())
        if tot > 1e-20:
            qual[i] = min(float((seg_b ** 2).sum()) / tot, 1.0)
        k = 0
        for w in WINS:
            m = (t_iv > end - w) & (t_iv <= end)
            v = iv[m]
            v = v[(v > 1 / 0.6) & (v < 15)]
            if len(v) >= 3:
                out[i, k] = v.std() / v.mean()
                out[i, k + 1] = np.sqrt(np.mean(np.diff(v) ** 2))
            ma = (t > end - w) & (t <= end)
            a = np.abs(amp[ma])
            if len(a) >= 3 and a.mean() > 1e-12:
                out[i, k + 2] = a.std() / a.mean()
            k += 3
        now = ((t > end - 60) & (t <= end)).sum()
        before = ((t > end - 120) & (t <= end - 60)).sum()
        out[i, 9] = (now - before) / max(before, 1)
        m5 = (t_iv > end - 300) & (t_iv <= end)
        out[i, 10] = float((iv[m5] >= 10).sum())
        if len(seg_b) >= 64:
            f, p = sps.welch(seg_b, fs=FS_D, nperseg=min(len(seg_b), 256))
            q = p[(f >= 0.1) & (f <= 0.6)]
            if q.sum() > 1e-20:
                q = q / q.sum()
                out[i, 11] = float(-(q * np.log(q + 1e-12)).sum() / np.log(len(q)))
    return out, qual


def brv_features(X):
    """X (T, 1500, ≥3) g 단위 → (T, N_BRV) float32. 에포크마다 호흡 품질이 가장 높은 축의 값을 쓴다."""
    n = len(X)
    feats, quals = [], []
    for ax in range(3):
        raw, band = _axis_series(np.asarray(X[:, :, ax], dtype=np.float64).ravel())
        f, q = _axis_features(band, raw, n)
        feats.append(f)
        quals.append(q)
    best = np.stack(quals).argmax(0)
    return np.stack(feats)[best, np.arange(n)].astype(np.float32)


def cache_dir(d, force=False):
    from pathlib import Path
    done = 0
    for xf in sorted(Path(d).glob("X_*.npy")):
        out = xf.with_name("B2_" + xf.name[2:])
        if out.exists() and not force:
            continue
        np.save(out, brv_features(np.load(xf, mmap_mode="r")))
        done += 1
    print(f"=== {d}: BRV {done}개 생성", flush=True)


if __name__ == "__main__":
    import sys
    for d in sys.argv[1:]:
        cache_dir(d)

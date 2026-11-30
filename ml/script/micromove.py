"""미세 움직임 패턴 피처 — REM(근긴장 소실 + 짧은 경련성 움찔거림) vs Light(조용하다 가끔 큰 자세 변경).

tilt 채널(X[...,3], 에포크 평균에서 벗어난 L1 편차, 50Hz)에서 밤 기준 상대 임계값으로:
  twitch      에포크 안 짧은 돌출(0.5초 미만 지속, 밤 99퍼센타일 미만 크기)의 개수
  twitch5     과거 5분(10 에포크) twitch 합
  big         큰 움직임 여부(에포크 최대 tilt 가 밤 95퍼센타일 이상)
  since_big   마지막 큰 움직임 이후 에포크 수(최대 120)
  still_run   이 에포크를 포함한 '큰 움직임 없는' 연속 구간 길이(밤 종료 후 계산 — 앞뒤 모두 본다)
  until_big   다음 큰 움직임까지 에포크 수(최대 120, 밤 종료 후 계산)
"""
import numpy as np

FS = 50.0
M_NAMES = ["twitch", "twitch5", "big", "since_big", "still_run", "until_big"]
N_M = len(M_NAMES)


def micromove_features(X):
    t = np.asarray(X[:, :, 3], dtype=np.float64)          # (T, 1500)
    T = len(t)
    out = np.zeros((T, N_M), dtype=np.float32)
    if T == 0:
        return out
    dev = np.abs(t - np.median(t, axis=1, keepdims=True))
    noise = np.median(dev) + 1e-9
    peak = dev.max(axis=1)
    big_thr = np.quantile(peak, 0.95)
    spike_thr = 6.0 * noise
    for i in range(T):
        above = dev[i] > spike_thr
        if not above.any():
            continue
        # 연속 구간 길이 계산
        d = np.diff(np.concatenate([[0], above.astype(int), [0]]))
        starts, ends = np.where(d == 1)[0], np.where(d == -1)[0]
        lens = ends - starts
        small = [dev[i, s:e].max() < big_thr for s, e in zip(starts, ends)]
        out[i, 0] = float(np.sum((lens < 0.5 * FS) & np.asarray(small)))
    out[:, 1] = np.convolve(out[:, 0], np.ones(10), mode="full")[:T]
    big = peak >= big_thr
    out[:, 2] = big
    last = -10 ** 9
    for i in range(T):
        if big[i]:
            last = i
        out[i, 3] = min(i - last, 120)
    nxt = 10 ** 9
    for i in range(T - 1, -1, -1):
        if big[i]:
            nxt = i
        out[i, 5] = min(nxt - i, 120)
    i = 0
    while i < T:
        if big[i]:
            i += 1
            continue
        j = i
        while j < T and not big[j]:
            j += 1
        out[i:j, 4] = j - i
        i = j
    return out


def cache_dir(d, force=False):
    from pathlib import Path
    done = 0
    for xf in sorted(Path(d).glob("X_*.npy")):
        out = xf.with_name("M_" + xf.name[2:])
        if out.exists() and not force:
            continue
        np.save(out, micromove_features(np.load(xf, mmap_mode="r")))
        done += 1
    print(f"=== {d}: 미세움직임 {done}개 생성", flush=True)


if __name__ == "__main__":
    import sys
    for d in sys.argv[1:]:
        cache_dir(d)

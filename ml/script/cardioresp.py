"""PSG 심폐 신호 추출 — 폰 신호와 **같은 표현**으로 저장해 PSG→폰 전이학습의 다리로 쓴다(2026-11-30 계획 1단계).

논문 근거: RF-Sleep(호흡·심박 반사 파형 end-to-end, κ 0.70), WatchSleepNet(PSG IBI → 손목 PPG 전이),
레이더 적대적 전이(PSG→레이더 κ 0.65). 공통점은 '호흡 파형 + 박동 간격'을 공유 표현으로 쓴다는 것.

저장 파일(피험자별, subjects 디렉터리):
  R_<sid>.npy  (T, 240) float16  호흡 파형 — 8Hz, 0.1–0.6Hz 대역통과(영위상), 밤 단위 robust-z.
                PSG = 호흡벨트(가슴·배 평균), 폰 = 가속도 호흡 품질이 가장 높은 축.
  C_<sid>.npy  (T, 4)   심박 4열 [hr, quality, rmssd, hr_rel] — bcg.py 와 같은 열.
                PSG = ECG R파, 폰 = 가속도 BCG(bcg.py).
  CH_<sid>.npy (T, 6)   preprocess.build_hr_scalars(품질 하위 절반 결측) — 폰 쪽 CH 와 같은 정의.
  y_<sid>.npy  (T,)     4클래스 라벨.

사용:
  python cardioresp.py boas-download            # OpenNeuro ds005555, 호흡벨트 보유 기록만(약 9.4GB, 원본 보관)
  python cardioresp.py boas-build               # 내려받은 BOAS → R/C/CH/y (data/psg_cr/subjects)
  python cardioresp.py c18 --limit 150          # Challenge 2018 스트리밍: 받기 → 추출 → 원본 삭제
  python cardioresp.py accel <subjects 디렉터리...>  # 폰 쪽 R_ 파형 생성(C/CH 는 bcg 단계에서 이미 있음)
"""
import argparse
import gc
import os
from pathlib import Path

import numpy as np
from scipy import signal as sps

FS_R = 8.0
EPOCH_SEC = 30
R_LEN = int(FS_R * EPOCH_SEC)            # 240
OUT_DIR = Path(__file__).resolve().parents[1] / "data" / "psg_cr" / "subjects"
# ⚠️ 원본(BOAS EDF 9.4GB, C18 .mat)은 프로젝트 폴더에 두지 않는다 — ml/data 는 클라우드 동기화 경로라
# (폴더마다 desktop.ini) 수 GB 가 업로드되고, 실측으로 삭제한 .mat 이 남는 일이 있었다(2026-11-30).
# 동기화되지 않는 로컬 앱 데이터 아래에 둔다. SLEEP_RAW 환경변수로 바꿀 수 있다.
RAW_ROOT = Path(os.environ.get("SLEEP_RAW", Path(os.environ.get("LOCALAPPDATA", Path.home())) / "sleep_raw"))


# ── 공통: 호흡 파형 ────────────────────────────────────────────────────────────
def breath_wave(sig, fs, n_epochs):
    """임의 fs 호흡 신호 → (n_epochs, 240) float16. 8Hz, 0.1–0.6Hz 영위상 대역통과, 밤 robust-z."""
    from fractions import Fraction
    x = np.nan_to_num(np.asarray(sig, dtype=np.float64))
    x = x - x.mean()
    fr = Fraction(FS_R / fs).limit_denominator(1000)
    d = sps.resample_poly(x, fr.numerator, fr.denominator)
    sos = sps.butter(2, [0.1, 0.6], btype="band", fs=FS_R, output="sos")
    b = sps.sosfiltfilt(sos, d)
    iqr = np.percentile(b, 75) - np.percentile(b, 25)
    b = (b - np.median(b)) / (iqr + 1e-9)
    b = np.clip(b, -10, 10)
    out = np.zeros((n_epochs, R_LEN), dtype=np.float16)
    m = min(n_epochs, len(b) // R_LEN)
    out[:m] = b[:m * R_LEN].reshape(m, R_LEN)
    return out


# ── 공통: ECG → 박동 → 에포크 심박 4열 ─────────────────────────────────────────
def ecg_hr_features(ecg, fs, n_epochs):
    """ECG → (n_epochs, 4) [hr, quality, rmssd, hr_rel]. bcg.bcg_features 와 같은 열 의미.

    R파: 5–20Hz 대역통과 → 제곱 → 0.15초 이동평균 → 피크(간격 ≥ 0.3초, 높이 ≥ 국소 10초 창 90퍼센타일의 30%).
    quality = 에포크 안 박동 간격 중 생리 범위(0.4–1.5초)이고 직전 간격 대비 ±20% 이내인 비율.
    """
    x = np.nan_to_num(np.asarray(ecg, dtype=np.float64))
    sos = sps.butter(3, [5, min(20, fs / 2 * 0.9)], btype="band", fs=fs, output="sos")
    e = sps.sosfiltfilt(sos, x - x.mean()) ** 2
    w = max(1, int(0.15 * fs))
    e = np.convolve(e, np.ones(w) / w, mode="same")
    blk = int(10 * fs)
    nb = max(1, len(e) // blk)
    ref = np.repeat([np.percentile(e[i * blk:(i + 1) * blk], 90) if (i + 1) * blk <= len(e) else 0
                     for i in range(nb)], blk)
    ref = np.concatenate([ref, np.full(len(e) - len(ref), ref[-1] if len(ref) else 0.0)])
    pk, _ = sps.find_peaks(e, distance=int(0.3 * fs), height=0.3 * ref)
    t = pk / fs
    iv = np.diff(t)
    tiv = t[1:]
    out = np.zeros((n_epochs, 4), dtype=np.float32)
    for i in range(n_epochs):
        m = (tiv >= i * EPOCH_SEC) & (tiv < (i + 1) * EPOCH_SEC)
        v = iv[m]
        if len(v) < 5:
            continue
        ok = (v >= 0.4) & (v <= 1.5)
        rel = np.abs(np.diff(v)) / v[1:] <= 0.2
        good = v[1:][ok[1:] & rel]
        out[i, 1] = len(good) / max(len(v) - 1, 1)
        if len(good) >= 3:
            out[i, 0] = 60.0 / np.median(good)
            out[i, 2] = float(np.sqrt(np.mean(np.diff(good) ** 2)))
    q = out[:, 1]
    good = q > np.quantile(q, 0.5)
    ref_hr = float(np.median(out[good, 0])) if good.any() else 0.0
    if ref_hr > 0:
        out[:, 3] = out[:, 0] / ref_hr
    return out


def hr_scalars_from_c(c):
    from preprocess import build_hr_scalars
    hr = c[:, 0].astype(np.float64).copy()
    if not np.any(c[:, 1] > 0):                       # 심박 없는 기록(BOAS) — 전부 결측(플래그 0)
        return build_hr_scalars(np.full(len(c), np.nan))
    hr[c[:, 1] < np.quantile(c[:, 1], 0.5)] = np.nan
    hr[hr <= 0] = np.nan
    return build_hr_scalars(hr)


def save(sid, R, C, y, out_dir=OUT_DIR):
    out_dir.mkdir(parents=True, exist_ok=True)
    keep = (y >= 0) & (y < 4)
    np.save(out_dir / f"R_{sid}.npy", R[keep])
    np.save(out_dir / f"C_{sid}.npy", C[keep])
    np.save(out_dir / f"CH_{sid}.npy", hr_scalars_from_c(C)[keep])
    np.save(out_dir / f"y_{sid}.npy", y[keep].astype(np.int8))
    good = float((C[keep, 1] > 0.5).mean()) if keep.any() and C[:, 1].any() else 0.0
    print(f"  {sid}: 에포크 {int(keep.sum())} / ECG 품질>0.5 {good:.0%}", flush=True)


# ── BOAS ──────────────────────────────────────────────────────────────────────
def boas_download():
    """make_dataset.download_boas 는 이미 빌드된 subjects 가 있으면 건너뛰므로, 여기서는 그 검사 없이 받는다."""
    import urllib.request
    from make_dataset import BOAS_RAW, BOAS_S3
    BOAS_DIR = RAW_ROOT / "boas"
    BOAS_DIR.mkdir(parents=True, exist_ok=True)
    idx = BOAS_DIR / "channels.tsv"
    if not idx.exists():
        urllib.request.urlretrieve(f"{BOAS_RAW}/channels.tsv", idx)
    rows = [l.split("\t") for l in idx.read_text(encoding="utf-8").strip().splitlines()]
    head, body = rows[0], rows[1:]
    recs = [r[head.index("REC")] for r in body if r[head.index("PSG_BELTS")] == "1"]
    print(f"=== BOAS 내려받기 {len(recs)}개(호흡벨트 보유) ===", flush=True)
    for n, rec in enumerate(recs, 1):
        d = BOAS_DIR / rec / "eeg"
        d.mkdir(parents=True, exist_ok=True)
        base = f"{rec}_task-Sleep_acq-psg"
        edf, ev = d / f"{base}_eeg.edf", d / f"{base}_events.tsv"
        try:
            if not ev.exists():
                urllib.request.urlretrieve(f"{BOAS_RAW}/{rec}/eeg/{base}_events.tsv", ev)
            url = f"{BOAS_S3}/{rec}/eeg/{base}_eeg.edf"
            with urllib.request.urlopen(urllib.request.Request(url, method="HEAD")) as r:
                size = int(r.headers["Content-Length"])
            if not edf.exists() or edf.stat().st_size != size:
                urllib.request.urlretrieve(url, edf)
            print(f"  [{n}/{len(recs)}] {rec} {size / 1e6:.0f}MB", flush=True)
        except Exception as ex:
            print(f"  [{n}/{len(recs)}] {rec} 실패 {type(ex).__name__}: {ex}", flush=True)


def boas_build():
    from make_dataset import boas_records, read_boas_events, read_edf_header, read_edf_signals
    for rec, edf, ev in boas_records(RAW_ROOT / "boas"):
        sid = "BOAS_" + rec.replace("sub-", "")
        if (OUT_DIR / f"y_{sid}.npy").exists():
            continue
        import time
        if time.time() - edf.stat().st_mtime < 180:      # 내려받는 중일 수 있는 파일은 건너뛴다
            continue
        h = read_edf_header(edf)
        expect = 256 + h["ns"] * 256 + h["n_records"] * sum(h["nr_samples"]) * 2
        if edf.stat().st_size < expect:
            print(f"  {sid}: 파일이 잘렸음({edf.stat().st_size} < {expect}) — 건너뜀", flush=True)
            continue
        belts = [c for c in ("PSG_THOR", "PSG_ABD") if c in h["labels"]]
        ecgs = [c for c in h["labels"] if "ECG" in c.upper() or "EKG" in c.upper()]
        # BOAS 는 ECG 가 없다(채널: EEG 6 · EOG · EMG · THER · THOR · ABD, 실측 2026-11-30).
        # 호흡 파형만 쓰고 심박 4열은 0(품질 0) → CH 의 hr_available 도 0 이 되어 모델이 '심박 없음'으로 본다.
        if not belts:
            print(f"  {sid}: 호흡벨트 없음 / 전체 {h['labels']}", flush=True)
            continue
        y = read_boas_events(ev)
        n = min(len(y), int(h["n_records"] * h["rec_dur"] // EPOCH_SEC))
        sig, h = read_edf_signals(edf, belts + ecgs[:1])
        rb = h["rates"][h["labels"].index(belts[0])]
        belt = np.mean([np.asarray(sig[c], dtype=np.float64)[: int(n * EPOCH_SEC * rb)] for c in belts], axis=0)
        if ecgs:
            re_ = h["rates"][h["labels"].index(ecgs[0])]
            card = ecg_hr_features(sig[ecgs[0]][: int(n * EPOCH_SEC * re_)], re_, n)
        else:
            card = np.zeros((n, 4), dtype=np.float32)
        save(sid, breath_wave(belt, rb, n), card, y[:n])


# ── Challenge 2018 (스트리밍) ─────────────────────────────────────────────────
def c18(limit):
    import urllib.request
    from scipy.io import loadmat
    from make_dataset import C18_BASE, c18_stages_to_epochs, read_c18_header
    C18_DIR = RAW_ROOT / "c18"
    C18_DIR.mkdir(parents=True, exist_ok=True)
    rf = C18_DIR / "RECORDS"
    if not rf.exists():
        urllib.request.urlretrieve(f"{C18_BASE}/RECORDS", rf)
    names = [l.strip().strip("/") for l in rf.read_text(encoding="utf-8").split() if l.strip()][:limit]
    print(f"=== Challenge 2018 {len(names)}개 스트리밍(추출 후 원본 삭제) ===", flush=True)
    for k, name in enumerate(names, 1):
        sid = "C18_" + name
        if (OUT_DIR / f"y_{sid}.npy").exists():
            continue
        d = C18_DIR / name
        d.mkdir(parents=True, exist_ok=True)
        try:
            for ext in (".hea", ".arousal", ".mat"):
                f = d / f"{name}{ext}"
                if not f.exists() or f.stat().st_size == 0:
                    urllib.request.urlretrieve(f"{C18_BASE}/{name}/{name}{ext}", f)
            h = read_c18_header(d / f"{name}.hea")
            fs = h["fs"]
            n = h["n_samples"] // int(EPOCH_SEC * fs)
            y = c18_stages_to_epochs(d, name, n, fs)
            val = loadmat(d / f"{name}.mat")["val"]

            def ch(label):
                i = h["labels"].index(label)
                s = h["signals"][i]
                return (val[i].astype(np.float32) - s["baseline"]) / s["gain"]
            belt = (ch("ABD").astype(np.float64) + ch("CHEST")) / 2
            save(sid, breath_wave(belt, fs, n), ecg_hr_features(ch("ECG"), fs, n), y)
            del val
        except Exception as ex:
            print(f"  [{k}/{len(names)}] {name} 실패 {type(ex).__name__}: {ex}", flush=True)
        finally:
            gc.collect()
            for f in d.glob("*"):
                try:
                    f.unlink()
                except OSError as ex:
                    print(f"  ⚠️ 원본 삭제 실패 {f}: {ex}", flush=True)
            left = [f for f in d.glob("*") if f.is_file()]
            if left:
                raise SystemExit(f"원본이 남았습니다 — 디스크가 차기 전에 멈춥니다: {left}")
            try:
                d.rmdir()
            except OSError:
                pass
        if k % 10 == 0:
            print(f"  진행 {k}/{len(names)}", flush=True)


# ── 폰 쪽(가속도) 호흡 파형 ──────────────────────────────────────────────────
def accel_waves(dirs):
    """X_*.npy(50Hz) → R_*.npy. 축별 breath_wave 후, 에포크마다 B_*.npy 를 만든 축 선택 규칙과 같게
    60초 대역 전력비가 가장 높은 축을 고른다."""
    for d in map(Path, dirs):
        for xf in sorted(d.glob("X_*.npy")):
            out = xf.with_name("R_" + xf.name[2:])
            if out.exists():
                continue
            X = np.load(xf, mmap_mode="r")
            n = len(X)
            waves, pw = [], []
            for ax in range(3):
                w = breath_wave(np.asarray(X[:, :, ax], dtype=np.float64).ravel(), 50.0, n).astype(np.float32)
                waves.append(w)
                e = (w ** 2).mean(1)
                pw.append(np.convolve(e, np.ones(2) / 2, mode="same"))
            # robust-z 후 전력은 축 간 비교가 안 되므로 '규칙성'(자기상관 최대)으로 고른다
            reg = []
            for w in waves:
                ac = np.array([np.corrcoef(r[:-20], r[20:])[0, 1] if r.std() > 0 else 0 for r in w])
                reg.append(np.nan_to_num(np.abs(ac)))
            best = np.stack(reg).argmax(0)
            np.save(out, np.stack(waves)[best, np.arange(n)].astype(np.float16))
        print(f"=== {d}: 호흡 파형 생성", flush=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("boas-download")
    sub.add_parser("boas-build")
    c = sub.add_parser("c18")
    c.add_argument("--limit", type=int, default=150)
    a = sub.add_parser("accel")
    a.add_argument("dirs", nargs="+")
    args = ap.parse_args()
    if args.cmd == "boas-download":
        boas_download()
    elif args.cmd == "boas-build":
        boas_build()
    elif args.cmd == "c18":
        c18(args.limit)
    else:
        accel_waves(args.dirs)


if __name__ == "__main__":
    main()

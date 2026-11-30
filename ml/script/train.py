"""학습 — bidsleep 지도 사전학습 → sleep_accel 파인튜닝.

실행 예:
    python train.py pretrain                       # bidsleep 으로 사전학습(1회)
    python train.py finetune --fold 0 --tag base    # sleep_accel 파인튜닝(fold 하나)
    python train.py finetune --fold-loop --tag base  # 5-fold 전부

왜 사전학습을 bidsleep 으로 하는가: 주 데이터셋 sleep_accel 은 31명/24,899 에포크로 작은데,
bidsleep 은 **같은 모달리티·같은 채널 레이아웃**에 41명/168,695 에포크를 가진다. 라벨이 있는
데이터를 비지도로 쓰는 것은 낭비이므로 수면단계 지도학습으로 사전학습하고, 평가는 주
데이터셋 홀드아웃으로만 한다(도메인이 다르므로 섞지 않는다).

제네레이터를 쓰지 않는다: 에포크 전체가 RAM 에 들어간다(sleep_accel 24,899×1500×4×4B=598MB).
이전 설계는 tf.data.from_generator 가 단일 Python 스레드로 샘플당 2.5MB 배열을 만들어
A100 에서도 684ms/step 이었고, 한 fold 에 10~11시간이 걸렸다. 평탄 배열 하나를 올려 두고
윈도 시작 인덱스만 gather 하면 중복 복사도 Python 병목도 없다.
"""
import argparse
import shutil
import json
import warnings
from datetime import datetime
from pathlib import Path

import numpy as np
import tensorflow as tf

import model as model_module
from preprocess import (
    BID_SUBJECTS,
    BREATH_QUALITY_IDX,
    CLASS_NAMES,
    HR_AVAILABLE_IDX,
    HR_SCALAR_IDX,
    N_PSG_SCALARS,
    N_CLASSES,
    N_BREATH,
    N_SCALARS,
    N_TIME_BUCKETS,
    NEWCASTLE_SUBJECTS,
    PRETRAIN_POOL,
    PSG_COHORTS,
    PSG_SUBJECTS,
    RAW_CHANNELS,
    SA_SUBJECTS,
    WISDM_SUBJECTS,
    PSG_SCALAR_NAMES,
    SCALAR_NAMES,
    WINDOW,
    canonicalize_orientation,
    check_scalar_stats_width,
    norm_stats_path,
    time_feature_bucket,
)

BASE_DIR = Path(__file__).resolve().parent.parent
OUTPUT_DIR = BASE_DIR / "output"
PRETRAIN_WEIGHTS = OUTPUT_DIR / "pretrain_bidsleep.weights.h5"
# 목표 도메인(sleep_accel) 검증 kappa 로 고른 사전학습 체크포인트. bidsleep val 기준
# 체크포인트와 순위가 뒤집히는 것을 실측했으므로 둘을 따로 보관해 비교한다.
PRETRAIN_WEIGHTS_TARGET = OUTPUT_DIR / "pretrain_bidsleep.target.weights.h5"
# target 체크포인트를 "어느 피험자로 골랐는지" 기록한다. split_subjects 는 fold f 의 val 을
# group (f+1)%folds 로 잡는데 그게 곧 **fold f+1 의 테스트셋**이다. 따라서 사전학습 1회를
# 전 fold 가 공유하면 반드시 한 fold 가 오염된다 — 그 fold 를 막으려면 선택셋을 남겨야 한다.
PRETRAIN_SELECTION_PATH = OUTPUT_DIR / "pretrain_bidsleep.target.selection.json"
# bidsleep 홀드아웃 — pretrain/cotrain 이 **한 번도 보지 않은** 피험자 목록.
#
# 왜 생겼나: `split_subjects(..., folds=8, fold_index=0)` 의 test 그룹을 두 함수 모두
# `_` 로 버리고 있었다. 그래서 bidsleep 에는 학습에 안 쓴 피험자가 6명(22,117 에포크)
# 있는데도 평가에 쓸 수가 없었고, 모든 평가가 sleep_accel 테스트셋 5명(4,450 에포크)에
# 의존했다. bidsleep 홀드아웃이 더 나은 평가셋인 이유는 **심박이 원래 0%** 라
# 폰 조건과 같고 크기가 5배라는 것이다(피험자별 SE 0.0132).
# `postprocess.py evaluate --subjects bid` 가 이 파일을 읽는다.
BIDSLEEP_HOLDOUT_PATH = OUTPUT_DIR / "bidsleep_holdout.json"
# PSG 코호트에서 떼어 둔 홀드아웃 — **호흡/증류 기여를 재는 유일한 평가셋**이다.
# 가속도 소스에는 호흡이 없어(B=0, 게이트가 0) headline 에 전혀 나타나지 않는다.
PSG_HOLDOUT_PATH = OUTPUT_DIR / "psg_holdout.json"


# bidsleep 홀드아웃을 파일로 남긴다. 재계산하지 않고 기록하는 이유: SPLIT_SEED 나
# 데이터 파일 집합이 바뀌면 조용히 다른 집합이 되어, 과거 수치와 비교가 깨진다.
def record_bidsleep_holdout(train_ids, val_ids, holdout_ids):
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    BIDSLEEP_HOLDOUT_PATH.write_text(json.dumps(
        {"holdout": list(holdout_ids), "train": list(train_ids), "val": list(val_ids),
         "seed": SPLIT_SEED, "folds": 8, "fold_index": 0},
        indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"bidsleep 홀드아웃 기록: {BIDSLEEP_HOLDOUT_PATH} ({len(holdout_ids)}명 — "
          f"학습·검증에 쓰지 않았고 심박이 0% 라 폰 조건 평가에 쓴다)")
# WISDM 자기지도로 데운 에포크 인코더. pretrain/cotrain 이 --init-encoder 로 집어간다.
SSL_ENCODER_WEIGHTS = OUTPUT_DIR / "wisdm_encoder.weights.h5"

CONTEXT_LEN = 20          # 논문 4 의 Light/REM 최적 K(15~20). Deep 은 10 이 최적이라 ablation 대상.
BATCH_SIZE = 64
# 실측(T4): fold 하나가 221 steps × 232ms + 검증 ≈ 68초/에폭 → 40에폭 = 약 46분.
# 2단계 증류 구조로 개편하면서 1단계(PSG 교사) + 2단계(가속도 학생) 합산 에포크가
# 증가하므로, 각 단계별 기본값을 조정한다. EarlyStopping 이 중간에 끊으므로 실제 시간은
# 예산 내로 수렴한다.
EPOCHS = 60  # 2단계 학생 증류용 기본값 (40에서 상향)
PATIENCE = 15  # 증류가 더 많은 라운드를 필요로 하므로 완화 (8에서 상향)
# bidsleep 사전학습 전용 기본값. stride 1 로 돌리면 윈도가 12만 개(1,900 steps/에폭)라
# 에폭당 7.4분 → 60에폭 7.4시간으로 예산을 완전히 넘는다. stride 5 / 20에폭 ≈ 30분.
PRETRAIN_STRIDE = 5
PRETRAIN_EPOCHS = 20
# 파인튜닝은 사전학습보다 **10배 낮은 LR** 로 간다. 실측(fold 0): peak 1e-3 으로 돌리면
# val_macro_f1 최고점이 **1에폭**(warmup 중, peak 도달 전)이고 이후 val stage_loss 가
# 1.31 → 2.33 으로 폭발했다 — LR 이 1e-3 에 가까워지는 순간 사전학습된 표현이 파괴된다.
FINETUNE_LR = 1e-4
PEAK_LR = 1e-3
# 심박 **보조 출력** 가중치. 기본 0 — 심박이 이제 **입력**이라 그걸 출력으로 다시
# 예측하는 건 순환이다(입력을 베껴 쓰면 손실이 0 이 된다). 플래그는 남겨 두어
# 과거 ablation(`--hr-weight 0.2`)을 그대로 재현할 수 있게 한다.
HR_LOSS_WEIGHT = 0.0
LAMBDA_CRF = 0.5
FOCAL_GAMMA = 1.0
LABEL_SMOOTHING = 0.05
ROTATION_AUGMENT_PROB = 0.5
SPLIT_SEED = 20260101


# ============================================================
# 1. 데이터
# ============================================================
# 한 디렉터리의 피험자 id 목록을 돌려준다(새 포맷 X_/S_ 쌍이 있는 것만).
# 디렉터리 하나 또는 여럿을 받아 (sid → 디렉터리) 해석표를 만든다.
#
# 왜 여럿인가: PSG 분기가 sleep_edf 한 곳이 아니라 **sleep_edf + BOAS** 두 코호트를
# 함께 쓴다(BOAS 에만 호흡벨트가 있고, 그게 호흡 매핑을 배우는 유일한 소스다).
# 피험자 id 에 소스 접두사가 있어(EDF_* / BOAS_* / C18_*) 충돌하지 않는다.
# 파인튜닝에 **학습 전용으로만** 덧붙일 수 있는 소스.
#
# 왜 학습 전용인가: `split_subjects` 가 `rng.shuffle` 을 전체 목록에 돌리므로, 피험자를
# fold 에 섞으면 **모든 fold 의 구성원이 바뀌어** 이전 수치와 비교가 불가능해진다.
# train 에만 붙이면 val/test 는 sleep_accel 그대로라 직전 실행과 직접 비교된다.
EXTRA_TRAIN_SOURCES = {
    "newcastle": NEWCASTLE_SUBJECTS,
    "bidsleep": BID_SUBJECTS,
    "wisdm": WISDM_SUBJECTS,
}


def resolve_sources(directory):
    dirs = [directory] if isinstance(directory, (str, Path)) else list(directory)
    return [Path(d) for d in dirs if Path(d).exists()]


def subject_dir_map(directory):
    """sid → 그 피험자 파일이 있는 디렉터리. 앞선 디렉터리가 우선이다."""
    out = {}
    for d in resolve_sources(directory):
        for sid in list_subjects(d):
            out.setdefault(sid, d)
    return out


def list_subjects(directory):
    """X/S/y 가 모두 있고 **채널 수가 현재 포맷과 맞는** 피험자만 돌려준다.

    채널 검사가 왜 필요한가: `sleep_edf/subjects` 에 구버전 7채널 `X_EDF_ST*.npy` 42개가
    남아 있다(새 포맷은 4채널). 걸러내지 않으면 `load_split` 의 `np.concatenate` 가
    모양 불일치로 터지거나, 전부 구버전이면 **조용히 잘못된 입력으로 학습**한다.
    """
    # 디렉터리 여러 개를 받으면 각각을 훑어 합친다.
    srcs = resolve_sources(directory)
    if len(srcs) != 1:
        merged = []
        for d in srcs:
            merged.extend(list_subjects(d))
        return merged
    directory = srcs[0]
    # X/S/y 가 모두 있고 채널 수까지 맞는 피험자만 쓴다.
    out, stale = [], 0
    for xf in sorted(directory.glob("X_*.npy")):
        sid = xf.name.replace("X_", "").replace(".npy", "")
        if not ((directory / f"S_{sid}.npy").exists()
                and (directory / f"y_{sid}.npy").exists()):
            continue
        arr = np.load(xf, mmap_mode="r")
        ch_ok = arr.ndim == 3 and arr.shape[-1] == RAW_CHANNELS
        del arr
        if ch_ok:
            out.append(sid)
        else:
            stale += 1
    if stale:
        print(f"⚠️ {directory.name}: 채널 수가 맞지 않는 구버전 파일 {stale}개를 제외했습니다 "
              f"(현재 포맷 {RAW_CHANNELS}채널)")
    return out


# 피험자를 fold 로 나눈다. **에포크가 아니라 피험자 단위**여야 한다.
def split_subjects(subjects, folds=5, fold_index=0, seed=SPLIT_SEED):
    """`시계열 신경망…EEG` p.30·40 실측: 에포크 랜덤분할 86.91% vs 피험자 분할 78.67% —
    같은 특징·같은 4분류에서 8%p 차이다. 에포크 단위로 섞으면 같은 밤이 train/test 양쪽에
    들어가 지표가 부풀려진다."""
    subjects = list(subjects)
    # 고정 시드로 섞어 fold 구성이 실행마다 바뀌지 않게 한다.
    rng = np.random.default_rng(seed)
    rng.shuffle(subjects)
    if folds <= 1:
        n = len(subjects)
        return subjects[: int(n * 0.7)], subjects[int(n * 0.7): int(n * 0.85)], subjects[int(n * 0.85):]
    fold_index %= folds
    # ⚠️ val 은 (fold+1) 번째 그룹이다 — 그 그룹은 **다음 fold 의 test** 이기도 하다.
    # 그래서 사전학습 체크포인트 하나를 전 fold 가 공유하면 반드시 한 fold 가 오염된다(H12).
    groups = [list(g) for g in np.array_split(np.arange(len(subjects)), folds)]
    test = [subjects[i] for i in groups[fold_index]]
    val = [subjects[i] for i in groups[(fold_index + 1) % folds]]
    train = [subjects[i] for k, g in enumerate(groups)
             if k not in (fold_index, (fold_index + 1) % folds) for i in g]
    return train, val, test


# 피험자 목록을 평탄 배열 하나로 합치고, 피험자 경계를 넘지 않는 윈도 시작 인덱스를 만든다.
def load_split(directory, subjects, context_len, stride=1, canonicalize=True):
    # 디렉터리가 여럿이면 sid 별로 어디 있는지 찾아 둔다(단일 디렉터리면 그대로).
    srcs = resolve_sources(directory)
    where = ({sid: srcs[0] for sid in subjects} if len(srcs) == 1
             else subject_dir_map(directory))
    missing = [s for s in subjects if s not in where]
    if missing:
        raise SystemExit(f"피험자 파일을 찾을 수 없습니다: {missing[:5]} "
                         f"(디렉터리 {[str(d) for d in srcs]})")
    # 피험자별 배열을 하나의 평탄 배열로 이어 붙이고, 창의 시작 인덱스만 따로 모은다.
    # 이렇게 해야 gather 로 창을 즉석 구성할 수 있어 메모리가 절약된다.
    #
    # ⚠️ 두 번 훑는다. 1) 헤더만 읽어 총 길이를 세고 결과 배열을 **한 번에** 할당,
    # 2) 피험자별로 그 자리에 채운다. np.concatenate 를 쓰면 조각들과 결과가 동시에
    # 살아 있어 피크가 2배다 — PSG 는 197,632 에포크라 그 차이가 **4.7GB** 이고,
    # 가속도 split(123k 에포크)까지 얹으면 Colab 기본 런타임 12.7GB 를 넘겨 세션이 죽는다.
    #
    # 스토어를 float16 으로 두는 이유: make_dataset 이 어차피 float16 tf.Variable 로
    # 복사하므로 중간에 float32 로 들고 있을 이유가 없다. 실측 최대 |값| 은 PSG 703,
    # 가속도 6.9 로 float16 상한(65504)에 한참 못 미치고, 정규화로 std 로 나누므로
    # 상대정밀도 0.1% 면 충분하다. 이 변경으로 세 split 합계가 8.6GB -> 4.1GB 가 된다.
    ns, window, n_ch = [], None, None
    for sid in subjects:
        # mmap 은 헤더만 읽고 데이터는 건드리지 않는다 — 155명을 세도 1초가 안 걸린다.
        d = where[sid]
        Xh = np.load(d / f"X_{sid}.npy", mmap_mode="r")
        lens = [len(Xh),
                len(np.load(d / f"S_{sid}.npy", mmap_mode="r")),
                len(np.load(d / f"y_{sid}.npy", mmap_mode="r"))]
        hf = d / f"h_{sid}.npy"
        # h(심박)는 없을 수 있다. 있으면 길이 계산에 포함해야 아래 concatenate 가 맞는다.
        if hf.exists():
            lens.append(len(np.load(hf, mmap_mode="r")))
        ns.append(min(lens))
        window, n_ch = int(Xh.shape[1]), int(Xh.shape[2])

    total = int(sum(ns))
    if total == 0:
        return None

    X = np.empty((total, window, n_ch), dtype=np.float16)
    S_parts, y_parts, h_parts, b_parts, starts, owner = [], [], [], [], [], []
    offset = 0
    for i, (sid, n) in enumerate(zip(subjects, ns)):
        d = where[sid]
        chunk = np.load(d / f"X_{sid}.npy")[:n]
        if canonicalize:
            chunk = canonicalize_orientation(chunk)
        X[offset:offset + n] = chunk.astype(np.float16)
        # 다음 피험자를 읽기 전에 놓아준다 — 피크를 '한 사람 분'으로 묶는다.
        del chunk

        S_parts.append(np.load(d / f"S_{sid}.npy").astype(np.float32)[:n])
        y_parts.append(np.load(d / f"y_{sid}.npy").astype(np.int32)[:n])
        # 호흡 6열. **없는 소스는 0** 으로 채운다 — 품질 열이 0 이라 모델의 게이트가
        # 통째로 지운다(심박 hr_available 과 같은 규약). 기존 데이터셋을 다시 빌드하지
        # 않고도 호흡 분기를 붙일 수 있는 이유가 이것이다.
        bf = d / f"B_{sid}.npy"
        b_parts.append(np.load(bf).astype(np.float32)[:n] if bf.exists()
                       else np.zeros((n, N_BREATH), dtype=np.float32))
        hf = d / f"h_{sid}.npy"
        # 심박이 없는 소스(bidsleep 은 0%)는 NaN 으로 채운다 — 마스크 손실이 걸러낸다.
        h_parts.append(np.load(hf).astype(np.float32)[:n] if hf.exists()
                       else np.full(n, np.nan, dtype=np.float32))

        # ⚠️ 창은 **피험자 경계를 넘지 않는다** — offset 을 더해 전역 인덱스로 바꾼다.
        for s in range(0, n - context_len + 1, stride):
            starts.append(offset + s)
            owner.append(i)
        offset += n

        # 155명을 말없이 수 분간 읽으면 멈춘 것처럼 보인다 — 진행 상황을 찍는다.
        if (i + 1) % 20 == 0 or i + 1 == len(subjects):
            print(f"  로딩 {i + 1}/{len(subjects)}명  {offset:,} 에포크  {X.nbytes / 1e9:.2f}GB", flush=True)

    # 소스를 섞을 수 있게 되었으니(사전학습 풀·PSG 코호트) 폭 불일치를 **여기서** 잡는다.
    # 예전에는 np.concatenate 가 "dimension 1 has size 19 vs 18" 같은 원시 오류를 냈고,
    # 어느 소스가 낡았는지 알 수 없었다.
    for name, parts in (("S", S_parts), ("B", b_parts)):
        widths = {}
        for sid, arr in zip(subjects, parts):
            widths.setdefault(arr.shape[1], []).append(sid)
        if len(widths) > 1:
            detail = " / ".join(f"{w}열: {len(v)}명({', '.join(v[:3])}…)"
                                for w, v in sorted(widths.items()))
            raise SystemExit(
                f"{name}_*.npy 의 열 수가 소스마다 다릅니다 — {detail}" + chr(10) +
                "낡은 소스를 다시 빌드하세요: "
                "python make_dataset.py migrate --source hr_scalars")

    return {
        "X": X,
        "S": np.concatenate(S_parts),
        "y": np.concatenate(y_parts),
        "h": np.concatenate(h_parts),
        "B": np.concatenate(b_parts),
        "starts": np.asarray(starts, dtype=np.int32),
        "owner": np.asarray(owner, dtype=np.int32),
        "subjects": subjects,
    }


# 평탄 배열 + 시작 인덱스로 tf.data 파이프라인을 만든다. 윈도는 gather 로 즉석 구성한다.
def make_dataset(split, stats, context_len, batch_size, shuffle, augment,
                 input_prefix="", with_hr=True, hr_dropout=0.0, with_align=False,
                 release=True, breath_dropout=0.0):
    # 스토어는 **CPU 에 float16 으로** 둔다. load_split 이 이미 float16 으로 넘겨 주므로
    # 여기서는 같은 dtype 의 복사 한 번이다 — 그래도 numpy 원본과 TF 복사본이 잠시
    # 동시에 살아 있으므로(가속도 1.5GB x2) 아래에서 바로 원본을 놓아준다. Colab 기본
    # 런타임(12.7GB)에서 위험하다. 입력 특징의 표준편차가 ~0.46 이라 float16 의 상대정밀도
    # (~0.1%)로 충분하다. gather 직후 float32 로 캐스팅한다.
    with tf.device("/CPU:0"):
        X = tf.Variable(split["X"], trainable=False, dtype=tf.float16, name="X_store")
        S = tf.Variable(split["S"], trainable=False, dtype=tf.float32, name="S_store")
        y = tf.constant(split["y"], dtype=tf.int32)
        h = tf.constant(split["h"], dtype=tf.float32)
        # 호흡 6열. 스케일 불변 피처라 정규화 없이 그대로 넣는다 — 전부 Hz·초·비율
        # 이고 값 범위가 이미 0~1 근처다. 여기에 데이터셋별 z-정규화를 걸면
        # **스케일 불변성이 깨져** RIP↔초음파 전이가 무너진다(그게 설계의 전제다).
        B = tf.Variable(split["B"], trainable=False, dtype=tf.float32, name="B_store")
    # TF 가 복사를 끝냈으므로 numpy 원본을 놓아준다(피크 메모리 절반).
    # release=False 면 남겨 둔다 — 같은 split 으로 데이터셋을 하나 더 만들 때만 쓴다
    # (검증셋을 '심박 있음'/'심박 없음' 두 벌로 뽑는 경우). 검증셋은 작아서 부담이 없다.
    if release:
        split["X"] = None
        split["S"] = None
        split["B"] = None

    x_mean = tf.constant(stats["x_mean"], dtype=tf.float32)
    x_std = tf.constant(stats["x_std"], dtype=tf.float32)
    # ⚠️ 통계 폭이 S 배열과 다르면 여기서 멈춘다. 예전에는 mean 0 / std 1 로 패딩했는데,
    # 그 패딩이 18→19열 불일치를 감춰 사전학습 스칼라 투영층이 버려진 채 학습됐다.
    n_scal_s = int(S.shape[1])
    check_scalar_stats_width(stats, n_scal_s, "train.make_dataset")
    s_mean = tf.constant(np.asarray(stats["s_mean"], dtype=np.float32), dtype=tf.float32)
    s_std = tf.constant(np.asarray(stats["s_std"], dtype=np.float32), dtype=tf.float32)
    hr_mean = tf.constant(float(stats["hr_mean"]), dtype=tf.float32)
    hr_std = tf.constant(float(stats["hr_std"]), dtype=tf.float32)
    offsets = tf.range(context_len, dtype=tf.int32)
    # 드롭아웃이 끌 스칼라 열 마스크(끌 열 0, 나머지 1).
    #   가속도 분기: 심박 6열(hr_dbpm/hr_var5/hr_rel/hr_var15/hr_rmssd/hr_available)
    #               + 호흡 주기성(breath_regularity)은 드롭아웃에서 제외
    #   PSG 분기  : EEG·EOG·EMG 파생 8열(time_feature·cycle_* 는 남긴다 — 밤 위치는
    #               파형과 무관하게 항상 알 수 있으므로 끌 이유가 없다)
    #
    # 마스크는 S 배열의 실제 열 수로 만든다(위 check_scalar_stats_width 로 통계와 같음이 보장된다).
    drop_cols = np.ones(n_scal_s, dtype=np.float32)
    if n_scal_s == N_PSG_SCALARS:
        for k, nm in enumerate(PSG_SCALAR_NAMES):
            if nm.startswith(("eeg", "eog", "emg")):
                drop_cols[k] = 0.0
    else:
        drop_cols[list(HR_SCALAR_IDX) + [HR_AVAILABLE_IDX]] = 0.0
    keep_other = tf.constant(drop_cols, dtype=tf.float32)

    # 윈도 하나를 뽑아 정규화한다. 증강은 배치 단위 map 에서 한다.
    def gather_window(start):
        # 창 하나(context_len 개 에포크)의 전역 인덱스를 만든다.
        idx = start + offsets
        # float16 CPU 스토어에서 gather 한 뒤 float32 로 올려 정규화한다.
        raw = tf.cast(tf.gather(X, idx), tf.float32)
        scal = tf.gather(S, idx)
        if hr_dropout > 0.0:
            # ⚠️ **창 단위**로 통째로 끈다 — 에포크마다 들락거리게 하면 현실에 없는
            # 깜빡임 패턴을 배운다. 사용자는 웨어러블을 밤새 차거나 아예 안 차거나다.
            # PSG 분기에서는 같은 장치가 '모델이 스칼라에만 기대지 않게' 막는다 —
            # PSG 스칼라만으로 로지스틱 회귀가 kappa 0.51 을 내므로, 그대로 두면
            # 공유 Bi-GRU 가 시퀀스 구조 대신 스칼라를 베껴 쓰는 쪽으로 학습된다.
            #
            # 왜 필요한가: 폰에는 심박 소스가 없다(앱 코드 grep 0건). 학습에서만 심박을
            # 보여 주면 추론 때 그 열이 상수가 되는 train/serve 괴리가 생긴다. 여기서
            # **정규화 전 원시 0** 으로 떨구므로, 정규화 후 값이 폰이 보내는 값과
            # 정확히 같아진다((0 - s_mean)/s_std).
            keep = tf.cast(tf.random.uniform([]) >= hr_dropout, tf.float32)
            scal = scal * (keep_other + (1.0 - keep_other) * keep)
        breath = tf.gather(B, idx)
        if breath_dropout > 0.0:
            # 심박과 같은 이유로 **창 단위**다. 초음파 호흡은 켜져 있거나 꺼져 있거나이고
            # (권한·배터리·기기), 꺼진 밤에도 모델이 degrade 만 하게 만들어야 한다.
            # 6열을 통째로 0 으로 떨구면 품질 열도 0 이 되어 모델의 게이트가 지운다 —
            # 호흡 없는 밤의 입력과 **정확히 같은 값**이 된다.
            keep_b = tf.cast(tf.random.uniform([]) >= breath_dropout, tf.float32)
            breath = breath * keep_b
        return ((raw - x_mean) / x_std, (scal - s_mean) / s_std,
                tf.gather(y, idx), (tf.gather(h, idx) - hr_mean) / hr_std, breath)

    ds = tf.data.Dataset.from_tensor_slices(split["starts"])
    if shuffle:
        ds = ds.shuffle(min(len(split["starts"]), 20000), reshuffle_each_iteration=True)
    ds = ds.map(gather_window, num_parallel_calls=tf.data.AUTOTUNE)
    ds = ds.batch(batch_size, drop_remainder=shuffle)
    if augment:
        ds = ds.map(augment_batch, num_parallel_calls=tf.data.AUTOTUNE)
    ds = ds.map(
        # 입력 이름은 분기마다 다르다(PSG 는 psg_ 접두사). 심박 타깃은 PSG 에 없다 —
        # 모델 출력에 없는 키를 넘기면 Keras 가 거부하므로 아예 만들지 않는다.
        # align 타깃은 **stage 라벨 그대로**다 — 정렬 손실이 "같은 단계끼리" 묶는 데
        # 라벨을 쓰기 때문이다. 출력 이름이 있어야 Keras 가 손실을 연결해 준다.
        lambda raw, scal, stage, hr, breath: (
            {f"{input_prefix}raw_input": raw, f"{input_prefix}scalar_input": scal,
             f"{input_prefix}breath_input": breath},
            ({"stage": stage, "hr": hr, "align": stage} if with_hr
             else {"stage": stage, "align": stage}) if with_align
            else ({"stage": stage, "hr": hr} if with_hr else {"stage": stage}),
        ),
        num_parallel_calls=tf.data.AUTOTUNE,
    )
    return ds.prefetch(tf.data.AUTOTUNE)


# ============================================================
# 짝지은 per-sample 증류용 데이터셋
# ============================================================
# 왜 필요한가(계획 2b): 지금 cotrain 이 쓰는 `distribution_distill_loss` 는 클래스별
# logit **평균/분산만** 맞추는 모멘트 매칭이다. 그걸 쓴 이유가 코드에 적혀 있다 —
# "PSG/가속도 에포크가 1:1 로 짝지어지지 않으므로(피험자가 다름)". **가속도에는 맞지만
# 호흡에는 틀렸다**: BOAS·Challenge 2018 은 같은 밤, 같은 에포크에 EEG 와 호흡벨트를
# 함께 기록한다. 그래서 호흡 쪽은 진짜 per-sample KD 가 성립한다.
#
# 학생에게는 **호흡 6열만** 준다. 가속도 원시·스칼라는 "값이 없음"에 해당하는 정규화된
# 0 으로 막는다 — hr_dropout 이 쓰는 것과 같은 규약이라(정규화 **전** 원시 0) 추론 때
# 들어오는 값과 정확히 같다. 공유 `td_breath` 와 공유 Bi-GRU 를 통해 학습되므로,
# 여기서 배운 매핑이 폰 분기로 그대로 넘어간다.
def make_paired_kd_dataset(breath, labels, starts, teacher_logits, stats,
                           context_len, batch_size, min_quality=0.1):
    """(호흡 6열, 금라벨, 같은 에포크 교사 logits) 창 데이터셋.

    돌려주는 값: (ds, n_windows). 품질이 낮은 창은 **버린다** — sleep_edf 는 호흡이
    1Hz(SC)/없음(ST)이라 B 가 전부 0 이고, 그런 창은 게이트가 지워 기울기가 0 이라
    학습에 기여하지 않으면서 스텝만 먹는다.
    """
    idx = np.asarray(starts, dtype=np.int64)[:, None] + np.arange(context_len, dtype=np.int64)[None, :]
    b_win = np.asarray(breath, dtype=np.float32)[idx]          # (W, T, N_BREATH)
    y_win = np.asarray(labels, dtype=np.int32)[idx]            # (W, T)
    t_win = np.asarray(teacher_logits, dtype=np.float32)       # (W, T, K)
    if len(t_win) != len(b_win):
        raise SystemExit("짝짓기 실패: 교사 logits " + str(len(t_win))
                         + " 창 != 호흡 " + str(len(b_win)) + " 창. "
                         "make_dataset(shuffle=False) 의 창 순서가 starts 와 같아야 한다.")
    keep = b_win[:, :, BREATH_QUALITY_IDX].mean(axis=1) > min_quality
    n_total = len(b_win)
    b_win, y_win, t_win = b_win[keep], y_win[keep], t_win[keep]
    print("짝지은 KD 창 " + str(len(b_win)) + " / " + str(n_total)
          + " (호흡 품질 > " + str(min_quality) + " 인 창만)")
    if len(b_win) == 0:
        return None, 0

    # 가속도 입력 자리는 '값 없음' = 정규화된 0 으로 고정한다.
    raw_const = (0.0 - np.asarray(stats["x_mean"], np.float32)) / np.asarray(stats["x_std"], np.float32)
    scal_const = (0.0 - np.asarray(stats["s_mean"], np.float32)) / np.asarray(stats["s_std"], np.float32)
    raw_c = tf.constant(raw_const, dtype=tf.float32)
    scal_c = tf.constant(scal_const, dtype=tf.float32)

    ds = tf.data.Dataset.from_tensor_slices((b_win, y_win, t_win))
    ds = ds.shuffle(min(len(b_win), 20000), reshuffle_each_iteration=True)
    ds = ds.batch(batch_size, drop_remainder=True)

    def to_inputs(b, s, tl):
        n = tf.shape(b)[0]
        raw = tf.broadcast_to(raw_c, (n, context_len, WINDOW, RAW_CHANNELS))
        scal = tf.broadcast_to(scal_c, (n, context_len, tf.shape(scal_c)[0]))
        return ({"raw_input": raw, "scalar_input": scal, "breath_input": b},
                {"stage": s, "teacher_logits": tl})

    ds = ds.map(to_inputs, num_parallel_calls=tf.data.AUTOTUNE)
    return ds.repeat().prefetch(tf.data.AUTOTUNE), len(b_win)


# 무작위 3D 회전 증강 — 폰 위치/매트리스에 따라 축이 달라지는 것에 대한 강건성.
def augment_batch(raw, scal, stage, hr, breath):
    """자세 보정(canonicalize_orientation)이 중력 방향을 이미 맞춰 두므로, 이 증강은
    남은 **z축 회전(요)과 소각 흔들림**에 대비하는 잔여 강건성 장치다. 정규화 후 값에
    적용하지만 x/y/z 세 채널의 상대 관계만 바꾸므로 의미가 보존된다."""
    batch = tf.shape(raw)[0]
    q = tf.random.normal((batch, 4))
    q = q / tf.norm(q, axis=-1, keepdims=True)
    w, qx, qy, qz = q[:, 0], q[:, 1], q[:, 2], q[:, 3]
    # z축 회전행렬을 배치마다 만든다(x/y 만 섞고 z 는 보존).
    rot = tf.stack([
        tf.stack([1 - 2 * (qy * qy + qz * qz), 2 * (qx * qy - w * qz), 2 * (qx * qz + w * qy)], -1),
        tf.stack([2 * (qx * qy + w * qz), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz - w * qx)], -1),
        tf.stack([2 * (qx * qz - w * qy), 2 * (qy * qz + w * qx), 1 - 2 * (qx * qx + qy * qy)], -1),
    ], axis=1)

    xyz = raw[:, :, :, 0:3]
    rotated = tf.einsum("btwc,bkc->btwk", xyz, rot)
    tilt = tf.reduce_sum(
        tf.abs(rotated - tf.reduce_mean(rotated, axis=2, keepdims=True)), axis=-1, keepdims=True
    )
    augmented = tf.concat([rotated, tilt], axis=-1)
    keep = tf.reshape(tf.random.uniform((batch,)) <= ROTATION_AUGMENT_PROB, (batch, 1, 1, 1))
    # 호흡 6열은 그대로 통과시킨다 — 가속도 축 회전과 물리적으로 무관하다.
    return tf.where(keep, augmented, raw), scal, stage, hr, breath


# ============================================================
# 2-b. 잠재공간 정렬 — 클래스 프로토타입 맞추기
# ============================================================
# 왜 필요한가: 두 인코더는 이미 같은 64차원을 내고 분류 헤드·CRF 도 공유한다. 그런데
# **같은 차원인 것과 같은 공간에 있는 것은 다르다** — 두 인코더가 64차원의 서로 다른
# 영역을 쓰면 공유 Bi-GRU 는 양쪽 어디에도 안 맞는 타협을 배운다. 실측 H13 이 정확히
# 그 모양이었다(공동학습이 가속도 성능을 0.4704 → 0.4119 로 깎았다).
#
# ⚠️ 가속도와 PSG 를 **동시에 측정한 데이터가 0개**다(sleep_edf 에 가속도 없음,
# sleep_accel/bidsleep 에 PSG 없음). 그래서 샘플 단위 대응(증류)은 학습 자체가 불가능하고,
# 가능한 것은 **분포 단위 정렬**뿐이다. 라벨은 양쪽에 다 있으므로 클래스 조건부로 건다:
#
#     "같은 수면 단계의 가속도 임베딩 평균 = 같은 단계의 PSG 임베딩 평균"
#
# 방향은 **가속도 → PSG 한쪽**이다. 양방향으로 당기면 교사(PSG)가 학생 쪽으로 끌려와
# 전이할 구조 자체가 무너진다.
class PrototypeAligner:
    """클래스별 PSG 임베딩 프로토타입을 들고 있다가 가속도 배치를 그쪽으로 당긴다.

    두 분기가 **서로 다른 `.fit()` 호출**이라 한 배치 안에서 맞댈 수 없다 —
    그래서 PSG 라운드에서 프로토타입을 `tf.Variable` 에 EMA 로 쌓아 두고,
    가속도 라운드에서 그 저장값을 향해 당긴다(저장값은 stop_gradient).
    """

    # 클래스별 프로토타입을 `tf.Variable` 버퍼로 들고 EMA 로 갱신한다.
    # 왜 변수에 담아 두는가: 두 분기가 **서로 다른 `.fit()` 호출**이라 한 배치 안에서
    # 양쪽 임베딩을 맞댈 수 없다. 그래서 PSG 쪽 프로토타입을 저장해 두고, 가속도 배치가
    # 그 저장된 값(stop_gradient)을 향해 당겨지게 한다.
    def __init__(self, n_classes=N_CLASSES, dim=None, ema=0.9):
        dim = dim or model_module.ALIGN_DIM
        # L2 정규화된 프로토타입. 초기값 0 은 "아직 못 봤다"는 뜻이고 seen 으로 구분한다.
        self.protos = tf.Variable(tf.zeros((n_classes, dim)), trainable=False,
                                  name="psg_prototypes")
        self.seen = tf.Variable(tf.zeros((n_classes,)), trainable=False,
                                name="psg_proto_seen")
        self.ema = float(ema)
        self.n_classes = n_classes

    # 배치에서 클래스별 평균 임베딩과 "그 클래스가 배치에 있었는지"를 만든다.
    @staticmethod
    def _batch_prototypes(embeds, labels, n_classes):
        # (B,T,D) -> (N,D), (B,T) -> (N,)
        flat = tf.reshape(embeds, (-1, tf.shape(embeds)[-1]))
        lab = tf.reshape(tf.cast(labels, tf.int32), (-1,))
        onehot = tf.one_hot(lab, n_classes, dtype=flat.dtype)          # (N,C)
        counts = tf.reduce_sum(onehot, axis=0)                          # (C,)
        sums = tf.matmul(onehot, flat, transpose_a=True)                # (C,D)
        means = sums / tf.maximum(counts[:, None], 1.0)
        # ⚠️ **L2 정규화 후** 비교한다. 스케일까지 맞추려 들면 인코더가 출력을 통째로
        # 줄여 손실을 공짜로 낮추는 퇴화해를 찾는다(노름 붕괴).
        means = tf.math.l2_normalize(means, axis=-1)
        present = tf.cast(counts > 0.0, flat.dtype)                     # (C,)
        return means, present

    # PSG 라운드용 손실 — 그래디언트 없이 프로토타입만 갱신한다.
    def psg_update_loss(self, y_true, y_pred):
        means, present = self._batch_prototypes(
            tf.stop_gradient(y_pred), y_true, self.n_classes)
        blended = self.ema * self.protos + (1.0 - self.ema) * means
        blended = tf.math.l2_normalize(blended, axis=-1)
        # 처음 보는 클래스는 EMA 로 섞을 과거가 없으므로 배치 평균을 그대로 넣는다.
        first = tf.cast(self.seen <= 0.0, means.dtype)[:, None]
        updated = first * means + (1.0 - first) * blended
        mask = tf.cast(present > 0.0, means.dtype)[:, None]
        self.protos.assign(mask * updated + (1.0 - mask) * self.protos)
        self.seen.assign(tf.maximum(self.seen, present))
        # 손실에는 기여하지 않는다 — 교사를 학생 쪽으로 끌면 안 된다.
        return tf.zeros((), dtype=y_pred.dtype)

    # 가속도 라운드용 손실 — 저장된 PSG 프로토타입을 향해 당긴다.
    def accel_align_loss(self, y_true, y_pred):
        means, present = self._batch_prototypes(y_pred, y_true, self.n_classes)
        target = tf.stop_gradient(self.protos)
        # 그 클래스가 **배치에 있고** PSG 쪽도 본 적 있을 때만 센다. 낡거나 빈
        # 프로토타입을 향해 당기면 잡음을 학습한다.
        mask = present * tf.cast(self.seen > 0.0, means.dtype)
        dist = tf.reduce_sum(tf.square(means - target), axis=-1)        # (C,)
        return tf.reduce_sum(dist * mask) / tf.maximum(tf.reduce_sum(mask), 1.0)

    # 진단용 — 두 분기 프로토타입의 코사인 유사도와 임베딩 노름.
    def report(self, accel_embeds, accel_labels):
        means, present = self._batch_prototypes(accel_embeds, accel_labels, self.n_classes)
        cos = tf.reduce_sum(means * self.protos, axis=-1).numpy()
        seen = (self.seen.numpy() > 0) & (present.numpy() > 0)
        norm = float(tf.reduce_mean(tf.norm(
            tf.reshape(accel_embeds, (-1, tf.shape(accel_embeds)[-1])), axis=-1)).numpy())
        return cos, seen, norm


# 라운드마다 정렬이 실제로 일어나는지 찍는다.
#
# 이게 없으면 "정렬 손실을 넣었는데 점수가 안 오른다"에서 멈춰 가중치만 바꿔 가며
# 헤매게 된다. 코사인 유사도가 **안 오르면 손실이 연결되지 않은 것**이고,
# 임베딩 노름이 급감하면 **둘 다 0 으로 보내는 퇴화해**를 찾은 것이다.
class AlignmentMonitor(tf.keras.callbacks.Callback):
    # n_batches 가 8 인 이유(실측): 1 배치만 모으면 **Wake 만** 보고한다. 검증셋은
    # 셔플하지 않으므로 첫 배치가 밤 앞부분(거의 전부 Wake)이기 때문이다. 8 배치를
    # 모아야 네 클래스가 모두 들어와 프로토타입 코사인이 의미를 갖는다.
    def __init__(self, aligner, embed_model, sample_ds, n_batches=8):
        super().__init__()
        self._aligner = aligner
        self._embed = embed_model
        self._ds = sample_ds
        # ⚠️ 배치 **여러 개**를 모은다. 검증셋은 섞지 않으므로 첫 배치는 밤 초반이고
        #    거의 Wake 뿐이다 — 한 배치만 보면 네 클래스 중 하나만 찍혀서
        #    "정렬이 됐는가"라는 핵심 질문에 답하지 못한다(실측으로 겪었다).
        self._n = n_batches

    # 라운드 끝마다 **정렬이 실제로 일어났는지** 두 숫자로 보고한다.
    #   코사인이 안 오르면 → 손실이 연결되지 않았다(가중치만 바꿔 가며 헤매지 말 것)
    #   노름이 급감하면 → 둘 다 0 으로 보내는 퇴화해를 찾은 것이다
    def on_epoch_end(self, epoch, logs=None):
        embeds, labels = [], []
        for inputs, targets in self._ds.take(self._n):
            lab = targets["stage"] if isinstance(targets, dict) else targets
            embeds.append(self._embed(inputs, training=False))
            labels.append(lab)
        if not embeds:
            return
        emb = tf.concat(embeds, axis=0)
        lab = tf.concat(labels, axis=0)
        cos, seen, norm = self._aligner.report(emb, lab)
        parts = [f"{CLASS_NAMES[c]} {cos[c]:+.3f}" for c in range(len(cos)) if seen[c]]
        missing = [CLASS_NAMES[c] for c in range(len(cos)) if not seen[c]]
        note = f"  (표본에 없음: {', '.join(missing)})" if missing else ""
        print(f" — 정렬 코사인: {'  '.join(parts) if parts else '(아직 프로토타입 없음)'}"
              f"  / 임베딩 노름 {norm:.3f}{note}")
        if logs is not None and parts:
            logs["align_cos"] = float(np.mean([cos[c] for c in range(len(cos)) if seen[c]]))


# ============================================================
# 2. 손실
# ============================================================
# 수면단계 손실을 만든다. loss_kind 로 H1 가설(가중치/focal 이 다수 클래스를 붕괴시킴)을 A/B 한다.
def make_stage_loss(crf, loss_kind="ce", class_weights=None, lambda_crf=LAMBDA_CRF,
                    gamma=FOCAL_GAMMA, label_smoothing=LABEL_SMOOTHING):
    """`수면 단계 분류 자동화` p.103 실측: CE 73.90% > Weighted CE 72.02% >
    Weighted Focal 71.07% > Focal 70.55%. 소수 클래스(N1) F1 도 plain CE 가 최고였다.
    그래서 **기본값을 plain CE 로** 두고 나머지는 선택지로만 남긴다."""
    use_focal = "focal" in loss_kind
    use_weights = "weighted" in loss_kind
    table = (tf.constant(np.asarray(class_weights, dtype=np.float32))
             if (use_weights and class_weights is not None) else None)

    # 실제 손실 함수. 바깥 make_stage_loss 가 고른 설정(ce/focal/가중치/CRF 혼합비)을
    # 클로저로 받아 쓴다 — Keras 에 넘길 수 있는 2인자 형태로 감싸기 위한 구조다.
    def loss_fn(y_true, y_pred):
        labels = tf.cast(y_true, tf.int32)
        logits = tf.cast(y_pred, tf.float32)
        one_hot = tf.one_hot(labels, N_CLASSES)
        smoothed = one_hot * (1.0 - label_smoothing) + label_smoothing / N_CLASSES
        # label_smoothing 은 과신을 막아 CRF 가 한 클래스로 쏠리는 것을 완화한다.
        ce = tf.keras.losses.categorical_crossentropy(smoothed, logits, from_logits=True)
        if use_focal:
            pt = tf.reduce_sum(smoothed * tf.nn.softmax(logits, axis=-1), axis=-1)
            ce = tf.pow(1.0 - pt, gamma) * ce
        if table is not None:
            ce = ce * tf.gather(table, labels)
        if lambda_crf > 0:
            nll = crf.neg_log_likelihood(logits, labels, normalize=True)  # (B,) per-epoch 스케일
            ce = ce + lambda_crf * nll[:, None]
        return ce

    return loss_fn


# 심박 보조 회귀 손실. 심박이 없는 에포크(NaN)는 마스킹한다.
def masked_hr_loss(y_true, y_pred):
    target = tf.reshape(tf.cast(y_true, tf.float32), (tf.shape(y_pred)[0], -1))
    pred = tf.reshape(tf.cast(y_pred, tf.float32), (tf.shape(y_pred)[0], -1))
    # 심박이 없는 에포크는 NaN 이다 — 마스크로 빼고 **있는 것만** 평균낸다.
    # bidsleep 은 심박 0% 라 이 손실이 항상 0 이 된다(실측).
    mask = tf.cast(tf.math.is_finite(target), tf.float32)
    target = tf.where(tf.math.is_finite(target), target, tf.zeros_like(target))
    sq = tf.square(pred - target) * mask
    return tf.reduce_sum(sq, axis=-1) / tf.maximum(tf.reduce_sum(mask, axis=-1), 1.0)


# 학습셋에서 `P(class | time_feature 버킷) / P(class)` 배수 표를 만든다(후처리 prior 용).
def compute_time_prior(split):
    """시간대별 클래스 prior 배수 (N_TIME_BUCKETS, N_CLASSES).

    왜 데이터로 뽑는가(실측, fold 0 학습 18명): 지금 `postprocess` 가 쓰는 고정 상수는
    밤을 2등분해 Deep 1.25/0.80, REM 0.80/1.25 를 곱하는데, 실제 배수는 훨씬 크고 구조적이다.

        버킷 0(0~1h): Wake 3.02 / Deep 1.86 / REM **0.052**  ← REM 잠복이 데이터에 그대로 있다
        버킷 1(1~2h): Deep **2.50**
        버킷 7(7~8h): Deep **0.023** / REM 1.65 / Wake 1.39(기상)

    고정 상수는 방향만 맞고 크기가 1/3 수준이며 Wake 추세(1.26→0.75)는 통째로 버린다.

    `time_feature`(경과시간/8h)로 색인하는 이유: **스트리밍에서 알 수 있는 값**이다.
    시퀀스 위치(i/N)는 밤이 끝나야 알 수 있어 앱의 실시간 추론에 쓸 수 없다.
    """
    # 스칼라에서 time_feature 열을 찾아 시간 버킷으로 바꾼다.
    idx = SCALAR_NAMES.index("time_feature")
    buckets = np.array([time_feature_bucket(v) for v in split["S"][:, idx]])
    y = split["y"]
    # 전체 클래스 비율. 버킷별 비율을 이걸로 나눠 '배수'를 만든다.
    overall = np.array([(y == c).mean() for c in range(N_CLASSES)])
    overall = np.where(overall <= 0, 1.0, overall)

    table = np.ones((N_TIME_BUCKETS, N_CLASSES), dtype=np.float32)
    counts = np.zeros(N_TIME_BUCKETS, dtype=np.int64)
    for b in range(N_TIME_BUCKETS):
        mask = buckets == b
        counts[b] = int(mask.sum())
        if counts[b] == 0:
            continue  # 샘플 없는 버킷은 1.0(영향 없음)으로 둔다
        # P(class | 시간버킷) / P(class). 1 보다 크면 그 시간대에 더 흔하다는 뜻이다.
        table[b] = np.array([(y[mask] == c).mean() for c in range(N_CLASSES)]) / overall
    return table, counts


# 클래스 빈도의 역수 기반 가중치(ablation 용). 기본 학습에서는 쓰지 않는다.
def compute_class_weights(y):
    # 빈도의 역수를 가중치로 쓴다 — 드문 클래스일수록 손실을 크게 본다.
    counts = np.bincount(y, minlength=N_CLASSES).astype(np.float64)
    counts = np.where(counts == 0, 1.0, counts)
    w = counts.sum() / (N_CLASSES * counts)
    return w.astype(np.float32)


# ============================================================
# 3. 콜백
# ============================================================
# 데이터셋 하나를 Viterbi 로 디코딩해 (정답, 예측) 평탄 배열을 돌려준다.
# 두 콜백이 같은 디코더를 쓰도록 공용화한 것 — 선택 기준과 보고 기준이 갈리면 안 된다.
def decode_dataset(model, crf, dataset):
    # 데이터셋 전체를 Viterbi 로 디코딩해 (정답, 예측) 평탄 배열을 만든다.
    # 두 콜백이 같은 디코더를 쓰도록 공용화한 함수다.
    y_true, y_pred = [], []
    for inputs, targets in dataset:
        logits = model(inputs, training=False)["stage"]
        y_pred.append(np.asarray(crf.viterbi_decode(logits)).ravel())
        y_true.append(np.asarray(targets["stage"]).ravel())
    if not y_true:
        return None, None
    return np.concatenate(y_true), np.concatenate(y_pred)


# ============================================================
# 사전학습 중에 **목표 도메인(sleep_accel) 검증셋** kappa 를 매 에폭 재서 최고점 가중치를
# 따로 저장한다.
# 왜 필요한가: 같은 pretrain 명령으로 만든 두 체크포인트에서 bidsleep val macro F1 은
# 0.5312 > 0.5233 인데 sleep_accel 테스트 kappa 는 0.1804 < 0.1934 로 **순서가 뒤집혔다**.
# 즉 사전학습 도메인의 검증 지표가 목표 도메인 성능을 예측하지 못한다. 그래서 목표 도메인
# 검증셋(테스트셋은 절대 건드리지 않는다)으로 고른 체크포인트를 같이 남겨 비교한다.
class TargetDomainSelect(tf.keras.callbacks.Callback):
    """목표 도메인 검증 kappa 가 올라갈 때만 가중치를 out_path 에 덮어쓴다."""

    # out_path 에 '목표 도메인 기준 최고점' 가중치만 남긴다. bidsleep val 기준
    # 체크포인트와 순위가 뒤집히는 것을 실측했으므로(목표 도메인은 ep3 정점,
    # bidsleep val 은 ep12 까지 간다) 둘을 따로 보관해 비교한다.
    def __init__(self, target_ds, crf, out_path):
        super().__init__()
        self._ds = target_ds
        self._crf = crf
        self._out = Path(out_path)
        # kappa 범위가 [-1,1] 이므로 -2 는 '아직 없음'을 뜻하는 안전한 초기값이다.
        self._best = -2.0

    def on_epoch_end(self, epoch, logs=None):
        # 목표 도메인 지표는 kappa 로 본다 — 클래스 재분배로 부풀릴 수 없기 때문이다.
        from sklearn.metrics import cohen_kappa_score, f1_score
        logs = logs if logs is not None else {}
        yt, yp = decode_dataset(self.model, self._crf, self._ds)
        if yt is None:
            return
        kappa = float(cohen_kappa_score(yt, yp, labels=list(range(N_CLASSES))))
        macro = float(f1_score(yt, yp, labels=list(range(N_CLASSES)),
                               average="macro", zero_division=0))
        # ⚠️ kappa 가 NaN 이면(예측·정답이 둘 다 한 클래스로 붙으면 그렇게 된다)
        # `nan > self._best` 가 **항상 False** 라 체크포인트가 한 번도 저장되지 않고,
        # 그 사실이 아무 데도 찍히지 않는다. 뒤의 finetune 이 그 파일을 찾다가 죽는다.
        if not np.isfinite(kappa):
            print(f" — target kappa: NaN (예측이 한 클래스로 붕괴) / macroF1: {macro:.4f}"
                  f" — 이 에폭은 선택 대상에서 제외한다")
            logs["target_kappa"] = -1.0
            logs["target_macro_f1"] = macro
            return
        logs["target_kappa"] = kappa
        logs["target_macro_f1"] = macro
        mark = ""
        if kappa > self._best:
            self._best = kappa
            self.model.save_weights(self._out)
            mark = "  <- 저장"
        print(f" — target kappa: {kappa:.4f} / macroF1: {macro:.4f}"
              f" (최고 {self._best:.4f}){mark}")


# ============================================================
# 매 에폭 끝에 검증셋 macro F1 을 Viterbi 디코딩으로 계산해 logs 에 넣는다.
class ValMacroF1(tf.keras.callbacks.Callback):
    """val_loss 가 아니라 **목표 지표를 직접** 감시한다. 그리고 보고·배포와 같은 디코더
    (Viterbi)로 평가한다 — argmax 로 모델을 선택하고 Viterbi 로 보고하면 서로 다른 대상을
    최적화하는 셈이 된다."""

    # crf 를 들고 있어야 하는 이유: 검증 지표를 **CRF Viterbi 경로**로 재야 학습
    # 지표와 보고 지표가 같은 디코딩을 쓴다. emission argmax 로 재면 조기종료가
    # 실제 성능과 다른 에폭을 고른다.
    def __init__(self, val_ds, crf, key="val_macro_f1"):
        super().__init__()
        # 검증 데이터셋과 CRF 를 들고 있다가 에폭 끝마다 디코딩해 지표를 만든다.
        self._val_ds = val_ds
        self._crf = crf
        # 같은 콜백을 '심박 있음'/'심박 없음' 두 벌로 붙이므로 logs 키를 받는다.
        self._key = key

    def on_epoch_end(self, epoch, logs=None):
        # 지연 임포트 — 콜백이 실제로 돌 때만 sklearn 을 끌어온다.
        from sklearn.metrics import f1_score
        logs = logs if logs is not None else {}
        yt, yp = decode_dataset(self.model, self._crf, self._val_ds)
        if yt is None:
            logs[self._key] = 0.0
            return
        score = f1_score(yt, yp, labels=list(range(N_CLASSES)), average="macro", zero_division=0)
        per_class = f1_score(yt, yp, labels=list(range(N_CLASSES)), average=None, zero_division=0)
        logs[self._key] = float(score)
        detail = " ".join(f"{n}={v:.3f}" for n, v in zip(CLASS_NAMES, per_class))
        print(f" — {self._key}: {score:.4f}  ({detail})")


# ============================================================
# 4. 학습 스테이지
# ============================================================
# 정규화 통계를 읽는다. 없으면 선행 단계를 안내하고 멈춘다.
def load_stats(source="bidsleep"):
    stats_path = norm_stats_path(source)
    if not stats_path.exists():
        raise SystemExit(
            f"{source} 정규화 통계가 없습니다: {stats_path}\n"
            f"먼저 실행하세요: python preprocess.py stats --sources {source}"
        )
    return np.load(stats_path, allow_pickle=True).item()


# 실행 디렉터리를 만들고 설정 스냅샷을 남긴다.
def make_run_dir(tag, config):
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    # run 디렉터리 이름에 타임스탬프를 넣어 덮어쓰기를 막는다.
    # config.json 을 함께 남겨 나중에 어떤 설정이었는지 복원할 수 있게 한다.
    run_dir = OUTPUT_DIR / f"{datetime.now():%Y%m%d_%H%M%S}_{tag}"
    run_dir.mkdir(parents=True, exist_ok=True)
    (run_dir / "config.json").write_text(
        json.dumps(config, indent=2, ensure_ascii=False, default=str), encoding="utf-8"
    )
    return run_dir


# WISDM 자기지도로 데운 인코더 가중치를 주입한다. 구조가 같으므로 그대로 load 된다.
# 사전학습 가중치(init_weights)를 함께 쓰면 그쪽이 인코더까지 덮으므로, 자기지도 인코더는
# **처음부터 학습할 때만** 의미가 있다 — 그 경우 경고를 찍고 건너뛴다.
def maybe_init_encoder(encoder, args, has_pretrained):
    # 플래그가 꺼져 있으면 아무것도 하지 않는다.
    if not getattr(args, "init_encoder", False):
        return False
    if not SSL_ENCODER_WEIGHTS.exists():
        raise SystemExit(f"{SSL_ENCODER_WEIGHTS} 가 없습니다. 먼저: python train.py ssl")
    if has_pretrained:
        print("⚠️ 사전학습 가중치가 인코더를 덮으므로 --init-encoder 를 건너뜁니다.")
        return False
    encoder.load_weights(SSL_ENCODER_WEIGHTS)
    print(f"WISDM 자기지도 인코더 주입: {SSL_ENCODER_WEIGHTS.name}")
    return True



# 스칼라 열이 늘어난 뒤의 구버전 체크포인트에서 td_scalar 커널만 늘려 이어받는다.
def migrate_scalar_kernel(train_model, init_weights, zero_cols):
    """사전학습 체크포인트의 `td_scalar` Dense 가 (구열수, 32) 인데 현재 모델이
    (N_SCALARS, 32) 일 때, 앞 구열수 행을 그대로 복사하고 **새 열은 0 행**으로 채운다.

    왜 이게 정확한가: 새로 늘어난 열(지금은 breath_regularity)은 학습 데이터에서 값이
    전부 0 이다. 정규화하면 (0-mean)/std 이고 그 열의 mean=0·std=1 이므로 입력이 정확히
    0 이다. 0 입력에 곱해지는 가중치 행은 출력에 기여하지 않으므로, 0 행을 붙인 (19,32)
    커널은 사전학습 (18,32) 커널과 **출력이 완전히 같다**. 그래서 70분짜리 재사전학습
    없이 이어받을 수 있다. 그 열의 기울기도 0 이라 0 으로 남는다 — 호흡 학습 데이터가
    없다는 사실이 가중치에 그대로 반영되는 것이고, 그게 정직한 상태다.

    zero_cols: 학습셋에서 값이 전부 0 인 열 인덱스 집합. 새 열이 여기에 들어 있지
    않으면(= 실제로 쓰이는 열이면) 0 으로 채우는 게 틀리므로 전이하지 않는다.
    """
    import h5py

    try:
        td = train_model.get_layer("td_scalar")
    except ValueError:
        return False
    kernel, bias = td.layer.weights[0], td.layer.weights[1]
    n_new, embed = int(kernel.shape[0]), int(kernel.shape[1])

    # 체크포인트에서 (n_old, embed) 커널 + (embed,) 바이어스를 가진 Dense 를 찾는다.
    found = []
    with h5py.File(init_weights, "r") as f:
        def visit(name, obj):
            if not isinstance(obj, h5py.Group) or "vars" not in obj:
                return
            vs = obj["vars"]
            if "0" not in vs or "1" not in vs:
                return
            w, b = vs["0"], vs["1"]
            if (w.ndim == 2 and w.shape[1] == embed and w.shape[0] < n_new
                    and b.shape == (embed,)):
                found.append((name, np.array(w), np.array(b)))
        f.visititems(visit)

    if len(found) != 1:
        # 후보가 0개면 전이할 게 없고, 2개 이상이면 어느 것이 td_scalar 인지 단정할 수 없다.
        return False
    name, old_w, old_b = found[0]
    n_old = old_w.shape[0]

    new_cols = [c for c in range(n_old, n_new)]
    not_zero = [c for c in new_cols if c not in zero_cols]
    if not_zero:
        names = [SCALAR_NAMES[c] if c < len(SCALAR_NAMES) else str(c) for c in not_zero]
        print(f"⚠️ td_scalar 전이를 건너뜁니다 — 새 열 {names} 이 학습셋에서 0 이 아닙니다. "
              f"0 행으로 채우면 사전학습과 출력이 달라집니다.")
        return False

    migrated = np.zeros((n_new, embed), dtype=np.float32)
    migrated[:n_old] = old_w
    kernel.assign(migrated)
    bias.assign(old_b.astype(np.float32))
    cols = [SCALAR_NAMES[c] if c < len(SCALAR_NAMES) else str(c) for c in new_cols]
    print(f"td_scalar 커널 전이: ({n_old}, {embed}) → ({n_new}, {embed}) "
          f"— 새 열 {cols} 은 학습셋에서 전부 0 이라 0 행으로 채웠다(출력 동일).")
    return True


# 학습 루프 공통부 — 데이터셋·모델·손실·콜백을 묶어 fit 한다.
def run_training(directory, subjects_tuple, args, tag, init_weights=None,
                 target_val=None):
    # 디렉터리가 여럿이면 **첫 번째**에서 통계 소스를 잡는다 — 합동 통계가
    # 그 경로에 저장된다(PSG=sleep_edf, 사전학습 풀=bidsleep).
    stats_source = resolve_sources(directory)[0].parent.name
    stats = load_stats(stats_source)
    train_ids, val_ids, test_ids = subjects_tuple
    print(f"\n분할: train {len(train_ids)} / val {len(val_ids)} / test {len(test_ids)} 명")

    train_split = load_split(directory, train_ids, args.context, args.stride, not args.no_canonicalize)
    # 검증은 겹치는 창으로 뽑는다. 비중첩(stride=context)이면 263 윈도(배치 5개)뿐이라
    # val_macro_f1 이 노이즈가 커서 EarlyStopping 의 restore_best_weights 가 운 좋은 에폭을
    # 고를 수 있다. 검증은 에폭 시간의 극히 일부라 4배로 늘려도 비용이 거의 없다.
    val_split = load_split(directory, val_ids, args.context,
                            max(1, args.context // 4), not args.no_canonicalize)
    if train_split is None or val_split is None:
        raise SystemExit("학습/검증 데이터가 비어 있습니다.")

    # ⚠️ 통계 폭 검사를 **여기서** 한다. make_dataset 까지 미루면 사전학습 로드·모델 빌드를
    # 다 지나간 뒤에 터져서, 통계가 낡은 것인지 체크포인트가 낡은 것인지 구분이 안 된다.
    check_scalar_stats_width(stats, int(train_split["S"].shape[1]), f"{stats_source} 통계")

    counts = np.bincount(train_split["y"], minlength=N_CLASSES)
    total = counts.sum()
    print("클래스 분포: " + "  ".join(
        f"{n} {c:,}({c / total:.1%})" for n, c in zip(CLASS_NAMES, counts)))
    print(f"학습 윈도 {len(train_split['starts']):,}개 / 검증 윈도 {len(val_split['starts']):,}개")

    config = vars(args) | {"tag": tag, "norm_stats_source": stats_source,
                           "train_subjects": train_ids,
                           "val_subjects": val_ids, "test_subjects": test_ids,
                           "class_counts": counts.tolist()}
    run_dir = make_run_dir(tag, config)

    init_transition = model_module.compute_transition_matrix(
        [train_split["y"]], prior_weight=args.transition_prior
    )
    np.save(run_dir / "init_transition_matrix.npy", init_transition)

    # ⚠️ make_dataset 이 split["S"] 를 비우므로(메모리 절약) **그 전에** 계산해야 한다.
    time_prior, bucket_counts = compute_time_prior(train_split)
    np.save(run_dir / "time_prior.npy", time_prior)
    print("시간대별 클래스 prior 배수(학습셋 추정):")
    print("  버킷  " + "".join(f"{n:>9}" for n in CLASS_NAMES) + "    에포크")
    for b, (row, n) in enumerate(zip(time_prior, bucket_counts)):
        print(f"  {b}({b}~{b+1}h)" + "".join(f"{v:>9.3f}" for v in row) + f"{n:>9,}")

    bundle = model_module.build_sleep_model(
        context_len=args.context, multiscale=not args.single_scale,
        init_transition_matrix=init_transition,
    )
    train_model, crf = bundle["train_model"], bundle["crf"]
    if init_weights is not None and Path(init_weights).exists():
        # 사전학습과 파인튜닝의 구조가 같으므로 이름 기반 부분 로드가 필요 없다. 컨텍스트
        # 길이가 달라도 가중치 모양은 바뀌지 않는다(T 에 의존하는 파라미터가 없다).
        #
        # ⚠️ skip_mismatch 로 **조용히** 넘기지 않는다. 실측 사고: 스칼라를 18→19열로
        # 늘린 뒤 체크포인트의 td_scalar/kernel 이 (18,32), 새 모델이 (19,32) 라
        # 이 레이어만 건너뛰어졌다 — 스칼라 분기(심박·활동량·주기 위상 전부)가 랜덤
        # 초기화된 채, 인코더는 동결된 상태로 학습해 그 수치를 성능으로 보고했다.
        # 건너뛴 레이어가 있으면 멈추고, 알고도 강행할 때만 --allow-skip-mismatch 를 쓴다.
        with warnings.catch_warnings(record=True) as caught:
            warnings.simplefilter("always")
            train_model.load_weights(init_weights, skip_mismatch=True)
        skipped = [str(w.message) for w in caught
                   if "could not be loaded" in str(w.message)
                   or "skip_mismatch" in str(w.message)]
        if skipped:
            # 스칼라 열이 늘어난 것만이 원인이라면 커널을 늘려 이어받는다 — 새 열이
            # 학습셋에서 전부 0 임을 확인하므로 사전학습과 출력이 같다(재사전학습 불필요).
            zero_cols = {c for c in range(train_split["S"].shape[1])
                         if not np.any(train_split["S"][:, c])}
            if migrate_scalar_kernel(train_model, init_weights, zero_cols):
                skipped = []
        if skipped:
            detail = (chr(10) + chr(10)).join(skipped)
            if not args.allow_skip_mismatch:
                raise SystemExit(
                    f"사전학습 가중치 {init_weights} 의 일부 레이어가 모양 불일치로 "
                    f"로드되지 않았습니다 — 그대로 학습하면 그 레이어는 랜덤 초기화입니다."
                    + chr(10) + detail + chr(10) + chr(10) +
                    "해결 중 하나를 고르세요:" + chr(10) +
                    "  1) 현재 아키텍처로 사전학습을 다시 만든다: python train.py pretrain" + chr(10) +
                    "  2) 사전학습 없이 학습한다: --no-pretrain" + chr(10) +
                    "  3) 알고도 강행한다(보고용 수치로 쓰지 말 것): --allow-skip-mismatch")
            print(f"⚠️⚠️ 사전학습 가중치 일부를 건너뜁니다(--allow-skip-mismatch): {detail}")
        print(f"사전학습 가중치 로드: {init_weights}"
              + (" (일부 스킵)" if skipped else " (전 레이어 일치)"))
    elif init_weights is not None:
        print(f"⚠️ 사전학습 가중치가 없습니다({init_weights}) — 처음부터 학습합니다.")

    # 자기지도 인코더 주입(사전학습 가중치가 없을 때만 의미가 있다).
    maybe_init_encoder(bundle["encoder"], args,
                       has_pretrained=init_weights is not None and Path(init_weights).exists())

    # 에포크 인코더(Multi-Scale CNN, 89,696 = 전체의 절반)를 동결한다. 근거:
    # `수면 단계 분류 자동화` p.97 표 4-12 — CNN 동결 81.08% vs 함께 학습 79.48%.
    # `이미지화된 생체신호` p.72 도 같은 2단계 전략(CNN 먼저 → 고정 → 시퀀스 모델만).
    # 피험자 18명짜리 데이터에 177k 파라미터를 전부 풀면 사전학습 표현이 1에폭에 지워진다.
    if args.freeze_encoder:
        bundle["encoder"].trainable = False
        print(f"에포크 인코더 동결: {bundle['encoder'].count_params():,} 파라미터를 고정")

    # 평가만 하고 학습은 건너뛴다 — "사전학습 가중치 자체가 이 데이터에서 얼마나 하는가"를
    # 측정하는 용도다. 파인튜닝이 오히려 깎고 있는지 판단하는 기준선이 된다.
    if args.eval_only:
        if init_weights is None or not Path(init_weights).exists():
            raise SystemExit("--eval-only 는 사전학습 가중치가 있어야 합니다.")
        bundle["infer_model"].save(run_dir / "infer_model.keras")
        learned = np.exp(crf.log_transitions.numpy())
        np.save(run_dir / "transition_matrix.npy", learned / learned.sum(axis=1, keepdims=True))
        print(f"\n[eval-only] 학습을 건너뛰고 사전학습 가중치로 평가합니다 → {run_dir}")
        return run_dir, bundle, test_ids

    # 드롭아웃은 **학습 split 에만** 건다 — 검증/평가는 데이터를 있는 그대로 봐야
    # '심박이 있을 때의 실력'과 '없을 때의 실력'을 따로 읽을 수 있다.
    train_ds = make_dataset(train_split, stats, args.context, args.batch, True,
                            not args.no_augment, hr_dropout=args.hr_dropout,
                            breath_dropout=args.breath_dropout)
    # ⚠️ 검증을 **두 벌** 만든다. 폰은 심박을 못 보내므로 배포 조건은 '심박 없음'인데,
    # 예전에는 심박이 전부 켜진 검증 지표로 체크포인트를 골랐다 — 배포 조건이 아닌
    # 조건으로 모델을 고른 것이다(실측 격차 0.5201 vs 0.4184). 이제 둘을 함께 찍고,
    # 선택 기준은 run_finetune 이 'val_nohr_macro_f1' 로 둔다.
    # hr_dropout=1.0 은 `uniform() >= 1.0` 이 항상 False 라 심박 6열을 **항상** 원시 0 으로
    # 떨군다(결정적) — postprocess 의 drop_hr 과 같은 조건이 된다.
    is_accel_branch = len(np.asarray(stats["s_mean"])) == N_SCALARS
    val_ds = make_dataset(val_split, stats, args.context, args.batch, False, False,
                          release=not is_accel_branch)
    val_nohr_ds = None
    if is_accel_branch:
        val_nohr_ds = make_dataset(val_split, stats, args.context, args.batch, False, False,
                                   hr_dropout=1.0)

    steps = max(1, len(train_split["starts"]) // args.batch)
    # ⚠️ 에폭당 스텝 상한. `--extra-train-sources` 로 학습 풀이 커지면 **한 에폭이
    # 통째로 비현실적**이 된다 — 실측 환산으로 sleep_accel 18명 226스텝(0.7분)이
    # newcastle+bidsleep 을 더하면 3,437스텝(11분)이 되고, fold 당 약 13시간이다.
    #
    # 상한을 걸면 에폭이 풀의 일부만 본다. `make_dataset` 의 shuffle 은
    # `reshuffle_each_iteration=True` 라 **에폭마다 다른 부분집합**을 보므로, 여러 에폭에
    # 걸쳐 풀 전체를 훑는다(권장값 500 × 20에폭 = 풀의 약 2.9회 통과).
    #
    # `.repeat()` 가 필요하다: make_dataset 은 유한 데이터셋을 돌려주므로 상한이
    # 데이터셋 길이보다 작으면 Keras 가 에폭마다 이터레이터를 다시 만든다(경고 + 셔플
    # 상태 손실). 무한 반복으로 바꿔 steps_per_epoch 가 그대로 창 샘플링이 되게 한다.
    cap = int(getattr(args, "max_steps_per_epoch", 0) or 0)
    if cap and cap < steps:
        print(f"에폭당 스텝 상한 {cap} 적용 (가용 {steps:,} / 풀의 {cap / steps:.0%}). "
              f"{args.epochs} 에폭이면 풀을 약 {cap * args.epochs / steps:.1f}회 통과한다.")
        steps = cap
        train_ds = train_ds.repeat()

    # 단계마다 LR 스케줄과 옵티마이저를 새로 만들어 컴파일한다. 인코더를 해제하는
    # 2단계는 **새 옵티마이저 + 훨씬 낮은 peak LR** 로 시작해야 사전학습 표현이
    # 유지된다(1단계의 Adam 모멘텀을 그대로 물려받으면 해제 직후 크게 튄다).
    def compile_phase(peak_lr, n_epochs):
        # ⚠️ warmup 에 상한을 둔다. `steps * 2` 만 쓰면 `--epochs 2` 로 돈 probe 는 **전 구간이
        # warmup** 이 되어 peak LR 에 도달조차 못 한다(실측: 442 스텝 warmup = 전체 442 스텝).
        # 그 probe 는 속도만 말해 주고 품질은 영원히 말해 주지 못한다 — 두 번 겪었다.
        total_steps = steps * max(1, n_epochs)
        warmup_steps = min(steps * 2, max(1, total_steps // 5))
        print(f"LR 스케줄: peak {peak_lr:g} / warmup {warmup_steps} 스텝 / 전체 {total_steps} 스텝")
        lr = tf.keras.optimizers.schedules.CosineDecay(
            initial_learning_rate=peak_lr * 0.1, decay_steps=total_steps,
            warmup_target=peak_lr, warmup_steps=warmup_steps,
        )
        train_model.compile(
            optimizer=tf.keras.optimizers.AdamW(learning_rate=lr, weight_decay=1e-4, clipnorm=1.0),
            loss={
                "stage": make_stage_loss(
                    crf, args.loss,
                    compute_class_weights(train_split["y"]) if "weighted" in args.loss else None,
                    args.lambda_crf, args.focal_gamma, args.label_smoothing,
                ),
                "hr": masked_hr_loss,
            },
            loss_weights={"stage": 1.0, "hr": args.hr_weight},
        )

    # 1단계 길이. --unfreeze-epoch N 이면 N 에폭 뒤 인코더를 풀고 2단계로 넘어간다.
    unfreeze_at = args.unfreeze_epoch if args.unfreeze_epoch > 0 else 0
    phase1_epochs = min(unfreeze_at, args.epochs) if unfreeze_at else args.epochs
    compile_phase(args.lr, phase1_epochs)
    train_model.summary(print_fn=lambda s: print(s))

    # ⚠️ 콜백 순서가 중요하다. EarlyStopping 은 logs 에 이미 들어 있는 값만 볼 수 있으므로
    # 지표를 만드는 콜백(ValMacroF1, TargetDomainSelect)이 **반드시 먼저** 와야 한다.
    # 이 순서가 틀리면 --pretrain-monitor target_kappa 가 조용히 동작하지 않는다.
    metric_cbs = [ValMacroF1(val_ds, crf, key="val_macro_f1")]
    if val_nohr_ds is not None:
        # 배포 조건(심박 없음) 지표. 선택 기준으로 쓰는 쪽이 이것이다.
        metric_cbs.append(ValMacroF1(val_nohr_ds, crf, key="val_nohr_macro_f1"))

    # 목표 도메인(sleep_accel) 검증셋이 주어지면 그 기준 최고점을 따로 저장한다.
    target_ckpt = None
    if target_val is not None:
        tgt_dir, tgt_ids = target_val
        tgt_split = load_split(tgt_dir, tgt_ids, args.context,
                               max(1, args.context // 4), not args.no_canonicalize)
        if tgt_split is None:
            print("목표 도메인 검증셋이 비어 있어 target 체크포인트 선택을 건너뜁니다.")
        else:
            print(f"목표 도메인 검증: {len(tgt_ids)}명 / "
                  f"{len(tgt_split['starts']):,} 윈도 (테스트셋 아님)")
            tgt_ds = make_dataset(tgt_split, stats, args.context, args.batch, False, False)
            target_ckpt = run_dir / "model.target.weights.h5"
            metric_cbs.append(TargetDomainSelect(tgt_ds, crf, target_ckpt))

    # 조기종료 감시 지표. target_kappa 는 목표 도메인 검증셋이 실제로 붙었을 때만 쓸 수 있다
    # (사전학습 실측: 목표 도메인 kappa 는 ep3 에서 정점인데 bidsleep val 은 ep12 까지 간다).
    monitor = args.pretrain_monitor
    if monitor == "target_kappa" and target_ckpt is None:
        print("⚠️ 목표 도메인 검증셋이 없어 --pretrain-monitor 를 val_macro_f1 로 되돌립니다.")
        monitor = "val_macro_f1"
    if monitor == "val_nohr_macro_f1" and val_nohr_ds is None:
        # PSG 분기(스칼라 11열)에는 심박 열이 없어 '심박 없음' 조건이 성립하지 않는다.
        print("⚠️ 심박 열이 없는 분기라 감시 지표를 val_macro_f1 로 되돌립니다.")
        monitor = "val_macro_f1"
    print(f"조기종료 감시 지표: {monitor} (patience {args.patience})")

    def phase_callbacks(append_log):
        # EarlyStopping 은 단계마다 새로 만든다 — patience 와 best 를 단계별로 리셋해야
        # 2단계(해제 직후 일시적으로 나빠지는 구간)가 1단계 best 때문에 즉시 끊기지 않는다.
        return metric_cbs + [
            tf.keras.callbacks.EarlyStopping(monitor=monitor, mode="max",
                                             patience=args.patience, restore_best_weights=True),
            tf.keras.callbacks.CSVLogger(str(run_dir / "train_log.csv"), append=append_log),
        ]

    print(f"[1단계] 인코더 {'동결' if args.freeze_encoder else '학습'} / "
          f"{phase1_epochs} 에폭 / peak LR {args.lr:g}")
    train_model.fit(train_ds, validation_data=val_ds, epochs=phase1_epochs,
                    steps_per_epoch=steps, callbacks=phase_callbacks(False))

    # 2단계: 인코더를 풀고 낮은 LR 로 이어 학습한다. 1단계 EarlyStopping 이
    # restore_best_weights 로 최고점을 복원한 뒤 시작하므로 이어받는 지점이 명확하다.
    if unfreeze_at and args.epochs > phase1_epochs:
        bundle["encoder"].trainable = True
        print(f"\n[2단계] 인코더 해제: {bundle['encoder'].count_params():,} 파라미터를 함께 학습 / "
              f"{args.epochs - phase1_epochs} 에폭 / peak LR {args.unfreeze_lr:g}")
        compile_phase(args.unfreeze_lr, args.epochs - phase1_epochs)
        train_model.fit(train_ds, validation_data=val_ds, epochs=args.epochs,
                        initial_epoch=phase1_epochs, steps_per_epoch=steps,
                        callbacks=phase_callbacks(True))

    bundle["infer_model"].save(run_dir / "infer_model.keras")
    train_model.save_weights(run_dir / "model.weights.h5")
    learned = np.exp(crf.log_transitions.numpy())
    learned = learned / learned.sum(axis=1, keepdims=True)
    np.save(run_dir / "transition_matrix.npy", learned)
    bundle["target_ckpt"] = target_ckpt
    print(f"\n산출물: {run_dir}")
    return run_dir, bundle, test_ids


# bidsleep 전체로 지도 사전학습한다(평가 없음 — 가중치만 만든다).
def run_pretrain(args):
    # 사전학습 풀 = bidsleep + Newcastle. 라벨된 가속도 피험자를 늘려 과적합을 줄인다
    # (실측 학습 loss 0.70 / 검증 1.80). sleep_accel 은 **넣지 않는다** — 파인튜닝·평가
    # 전용으로 남겨야 기존 수치와 비교할 수 있다.
    pool_dirs = [d for d in PRETRAIN_POOL if d.exists() and list(d.glob("S_*.npy"))]
    subjects = list_subjects(pool_dirs)
    if not subjects:
        raise SystemExit(f"{BID_SUBJECTS} 에 새 포맷 데이터가 없습니다. "
                         f"먼저: python make_dataset.py migrate --source bidsleep")
    pool_count = {}
    for sid in subjects:
        pool_count[sid.split("_")[0]] = pool_count.get(sid.split("_")[0], 0) + 1
    print("사전학습 풀: " + "  ".join(f"{k} {v}명" for k, v in sorted(pool_count.items())))
    # 사전학습은 윈도가 12만 개 규모라 stride/epochs 기본값을 따로 쓴다(시간 예산 참고).
    # 사용자가 CLI 로 명시했으면 그 값을 존중한다.
    if args.stride == 1:
        args.stride = PRETRAIN_STRIDE
    if args.epochs == EPOCHS:
        args.epochs = PRETRAIN_EPOCHS
    print(f"사전학습 설정: stride {args.stride} / {args.epochs} 에폭")

    # ⚠️ test 그룹을 버리지 않는다 — 이게 bidsleep 홀드아웃이고 폰 조건 평가셋이다.
    train_ids, val_ids, bid_holdout = split_subjects(subjects, folds=8, fold_index=0)
    record_bidsleep_holdout(train_ids, val_ids, bid_holdout)

    # 목표 도메인 검증셋 = sleep_accel fold 의 **val** 피험자. 테스트 피험자는 쓰지 않는다
    # (쓰면 체크포인트 선택이 테스트셋을 보게 되어 보고 수치가 낙관적으로 오염된다).
    target_val = None
    sa_subjects = list_subjects(SA_SUBJECTS)
    if sa_subjects:
        _, sa_val, _ = split_subjects(sa_subjects, folds=args.folds, fold_index=args.fold)
        target_val = (SA_SUBJECTS, sa_val)
    else:
        print("⚠️ sleep_accel 데이터가 없어 목표 도메인 체크포인트 선택을 건너뜁니다.")

    run_dir, bundle, _ = run_training(
        pool_dirs, (train_ids, val_ids, []), args,
        f"pretrain_{args.tag}" if args.tag else "pretrain", target_val=target_val
    )
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    bundle["train_model"].save_weights(PRETRAIN_WEIGHTS)
    print(f"사전학습 가중치 저장(bidsleep val 기준): {PRETRAIN_WEIGHTS}")
    ckpt = bundle.get("target_ckpt")
    if ckpt is not None and Path(ckpt).exists():
        shutil.copyfile(ckpt, PRETRAIN_WEIGHTS_TARGET)
        print(f"사전학습 가중치 저장(목표 도메인 kappa 기준): {PRETRAIN_WEIGHTS_TARGET}")
        # 어느 피험자로 골랐는지 남긴다 — run_finetune 이 테스트셋 겹침을 검사한다.
        PRETRAIN_SELECTION_PATH.write_text(json.dumps(
            {"subjects": list(target_val[1]), "fold": args.fold, "folds": args.folds},
            indent=2, ensure_ascii=False), encoding="utf-8")
        print(f"선택셋 기록: {PRETRAIN_SELECTION_PATH} "
              f"({len(target_val[1])}명 — 이 피험자들이 테스트셋인 fold 는 평가할 수 없다)")
        print("두 체크포인트를 --pretrain-select bid / target 으로 비교할 것.")
    return run_dir


# ============================================================
# WISDM 자기지도 사전학습 (디노이징 오토인코더)
# ============================================================
# 라벨이 없는 가속도(WISDM)로 **에포크 인코더만** 데운다. 입력에 가우시안 잡음을 섞고
# 원본을 복원하게 해서, 라벨 없이도 "가속도 파형의 구조"를 담는 필터를 학습시킨다.
# 디코더는 학습이 끝나면 버리고 인코더 가중치만 남긴다.
#
# ⚠️ **도메인 격차가 크다는 것을 먼저 알고 들어가야 한다**(실측):
#   WISDM 에포크 내부 std [0.105 0.122 0.106 0.151]  ← 걷기·조깅 등 일상활동
#   수면   에포크 내부 std [0.006 0.010 0.009 0.012]  ← 누워 있는 상태
# 움직임 크기가 약 12배 다르다. 그래서 이 사전학습이 **도움이 된다는 보장이 없고**,
# 효과는 `--init-encoder` 를 켠 run 과 끈 run 을 비교해 측정해야 한다.
def run_ssl(args):
    # 1) WISDM 피험자 목록. 라벨(y_)이 없으므로 list_subjects 대신 X/S 만 확인한다.
    subjects = []
    for xf in sorted(WISDM_SUBJECTS.glob("X_*.npy")):
        sid = xf.name.replace("X_", "").replace(".npy", "")
        if (WISDM_SUBJECTS / f"S_{sid}.npy").exists():
            arr = np.load(xf, mmap_mode="r")
            ok = arr.ndim == 3 and arr.shape[-1] == RAW_CHANNELS
            del arr
            if ok:
                subjects.append(sid)
    if not subjects:
        raise SystemExit(f"{WISDM_SUBJECTS} 에 WISDM 데이터가 없습니다. "
                         f"먼저: python make_dataset.py migrate --source wisdm")

    # 2) 정규화는 **가속도 도메인 통계**로 한다. 나중에 이 인코더를 쓰는 쪽(pretrain/cotrain)이
    #    같은 통계로 정규화하므로, 다른 통계로 데우면 입력 분포가 어긋나 전이가 깨진다.
    stats = load_stats("bidsleep")
    x_mean = stats["x_mean"].astype(np.float32)
    x_std = stats["x_std"].astype(np.float32)

    # 3) 에포크를 전부 메모리에 올린다(WISDM 은 5,602 에포크 = 134MB 라 부담이 없다).
    parts = []
    for sid in subjects:
        arr = np.load(WISDM_SUBJECTS / f"X_{sid}.npy").astype(np.float32)
        parts.append((arr - x_mean) / x_std)
    X = np.concatenate(parts)
    del parts
    print(f"WISDM 자기지도: 피험자 {len(subjects)}명 / 에포크 {len(X):,}")
    print(f"  정규화 후 채널별 std {np.round(X.std(axis=(0, 1)), 3)}")

    # 4) 검증용으로 10% 를 떼어 둔다. 재구성 손실이 내려가는지 확인하는 용도다.
    rng = np.random.default_rng(SPLIT_SEED)
    idx = rng.permutation(len(X))
    n_val = max(1, len(X) // 10)
    val_idx, train_idx = idx[:n_val], idx[n_val:]

    # 5) tf.data 파이프라인. 입력에만 잡음을 섞고 타깃은 깨끗한 원본이다(디노이징).
    noise = args.ssl_noise

    # 자기지도(디노이징 오토인코더)용 데이터셋. 입력에만 잡음을 섞고 목표는 원본이라
    # (입력, 목표) 쌍을 같은 배열에서 만든다. indices 로 train/val 을 가른다.
    def make_ds(indices, shuffle):
        ds = tf.data.Dataset.from_tensor_slices(X[indices])
        if shuffle:
            ds = ds.shuffle(min(len(indices), 8192), reshuffle_each_iteration=True)
        ds = ds.batch(args.batch, drop_remainder=shuffle)
        # 같은 배치에서 (잡음 입력, 깨끗한 타깃) 쌍을 만든다.
        ds = ds.map(lambda x: (x + tf.random.normal(tf.shape(x), stddev=noise), x),
                    num_parallel_calls=tf.data.AUTOTUNE)
        return ds.prefetch(tf.data.AUTOTUNE)

    train_ds, val_ds = make_ds(train_idx, True), make_ds(val_idx, False)

    # 6) 모델 조립 + 학습. 손실은 재구성 MSE 하나뿐이다.
    bundle = model_module.build_denoise_pretrain_model(multiscale=not args.single_scale)
    model, encoder = bundle["model"], bundle["encoder"]
    steps = max(1, len(train_idx) // args.batch)
    total = steps * args.epochs
    lr = tf.keras.optimizers.schedules.CosineDecay(
        initial_learning_rate=args.lr * 0.1, decay_steps=total,
        warmup_target=args.lr, warmup_steps=min(steps * 2, max(1, total // 5)))
    model.compile(optimizer=tf.keras.optimizers.AdamW(learning_rate=lr, weight_decay=1e-4),
                  loss="mse")
    print(f"잡음 std {noise} / {steps} 스텝 × {args.epochs} 에폭 = {total:,} 스텝")

    tag = f"ssl_{args.tag}" if args.tag else "ssl"
    config = vars(args) | {"tag": tag, "norm_stats_source": "bidsleep",
                           "train_subjects": subjects,
                           "val_subjects": [], "test_subjects": [], "class_counts": []}
    run_dir = make_run_dir(tag, config)
    hist = model.fit(train_ds, validation_data=val_ds, epochs=args.epochs,
                     steps_per_epoch=steps, shuffle=False, verbose=2,
                     callbacks=[tf.keras.callbacks.EarlyStopping(
                         monitor="val_loss", patience=args.patience,
                         restore_best_weights=True),
                         tf.keras.callbacks.CSVLogger(str(run_dir / "train_log.csv"))])

    # 7) 인코더만 저장한다. pretrain/cotrain 이 --init-encoder 로 집어간다.
    #    디코더는 버린다 — 수면 분류에 쓰이지 않는다.
    encoder.save_weights(SSL_ENCODER_WEIGHTS)
    first, best = hist.history["val_loss"][0], min(hist.history["val_loss"])
    print()
    print(f"재구성 val MSE {first:.4f} → {best:.4f} ({(1 - best / first) * 100:.0f}% 감소)")
    print(f"인코더 가중치 저장: {SSL_ENCODER_WEIGHTS}")
    print("→ pretrain/cotrain 에 --init-encoder 를 붙여 쓰고, 안 붙인 run 과 비교해 효과를 판정할 것")
    return run_dir



# ============================================================
# PSG 교사-학생 증류 (2단계)
# ============================================================
# 1단계: PSG 교사 분기만 학습해 수렴시킨다.
# 2단계: 교사를 동결하고 학생(가속도) 분기만 soft-label KL 증류 + 잠재정렬로 학습한다.
#
# 왜 2단계인가: 번갈아 공동학습(H13)은 가속도 성능을 0.4704 → 0.4119 로 깎았다.
# 교사가 아직 수렴하지 않은 상태에서 학생이 따라오면 잡음을 배운다. 교사를 먼저
# 동결하면 soft-label 이 안정되고 학생의 수렴을 제어할 수 있다.
def run_cotrain(args):
    # 가속도(학생) 쪽도 **사전학습 풀**을 쓴다 — bidsleep + Newcastle.
    # 노트북이 실제로 돌리는 경로는 cotrain 이므로, 여기에 넣지 않으면 Newcastle 이
    # 빌드돼 있어도 학습에 한 번도 쓰이지 않는다.
    accel_dirs = [d for d in PRETRAIN_POOL if d.exists() and list(d.glob("S_*.npy"))]
    accel_subjects = list_subjects(accel_dirs)
    # PSG 분기는 **코호트 전부**를 쓴다 — sleep_edf(197명) + BOAS + Challenge 2018.
    # 호흡 6열을 실제로 채우는 건 BOAS·C18 뿐이고, 공유 td_breath 가 거기서
    # "호흡 불규칙 → REM" 을 배워 가속도 분기로 전이한다.
    psg_dirs = [d for d in PSG_COHORTS if d.exists()]
    psg_subjects = list_subjects(psg_dirs)
    if not accel_subjects:
        raise SystemExit(f"{BID_SUBJECTS} 에 데이터가 없습니다.")
    if not psg_subjects:
        raise SystemExit(f"PSG 데이터가 없습니다({[str(d) for d in PSG_COHORTS]}). "
                         f"먼저: python make_dataset.py build --source edf_psg")
    by_src = {}
    for sid in psg_subjects:
        by_src[sid.split("_")[0]] = by_src.get(sid.split("_")[0], 0) + 1
    print("PSG 코호트: " + "  ".join(f"{k} {v}명" for k, v in sorted(by_src.items())))
    acc_src = {}
    for sid in accel_subjects:
        acc_src[sid.split("_")[0]] = acc_src.get(sid.split("_")[0], 0) + 1
    print("가속도 풀: " + "  ".join(f"{k} {v}명" for k, v in sorted(acc_src.items())))
    psg_stats_path = norm_stats_path("sleep_edf")
    if not psg_stats_path.exists():
        raise SystemExit(f"PSG 정규화 통계가 없습니다: {psg_stats_path}\n"
                         f"먼저: python preprocess.py stats --domain psg")

    if args.stride == 1:
        args.stride = PRETRAIN_STRIDE
    if args.epochs == EPOCHS:
        args.epochs = PRETRAIN_EPOCHS
    accel_stats = load_stats("bidsleep")
    psg_stats = np.load(psg_stats_path, allow_pickle=True).item()

    # ⚠️ pretrain 과 **같은 분할**이어야 한다(folds=8, fold_index=0). test 그룹은
    # 버리지 않고 bidsleep 홀드아웃으로 기록한다 — 폰 조건 평가셋이다.
    a_train, a_val, bid_holdout = split_subjects(accel_subjects, folds=8, fold_index=0)
    record_bidsleep_holdout(a_train, a_val, bid_holdout)
    # PSG 는 **공유부를 가르치는 용도**라 모델 선택에는 쓰지 않는다. 다만 일부를
    # 홀드아웃으로 떼어 둔다 — **호흡 분기·짝지은 KD 의 기여를 잴 수 있는 유일한
    # 평가셋**이기 때문이다(가속도 소스는 B 가 전부 0 이라 게이트가 지운다).
    # 비율이 0 이면 예전처럼 전원 학습한다.
    p_all = list(psg_subjects)
    frac = float(getattr(args, "psg_holdout_frac", 0.0) or 0.0)
    p_hold = []
    if frac > 0 and len(p_all) > 20:
        # ⚠️ **코호트별로 층화**한다. 무작위로 뽑으면 호흡을 가진 코호트(BOAS/C18)가
        # 홀드아웃에 하나도 안 들어갈 수 있고(로컬 실측: 20명 전원 EDF), 그러면
        # 호흡 기여를 잴 수 없다 — sleep_edf 는 호흡이 1Hz(SC)/없음(ST)이라 B 가 0 이다.
        rng_h = np.random.default_rng(SPLIT_SEED)
        by_prefix = {}
        for sid in p_all:
            by_prefix.setdefault(sid.split("_")[0], []).append(sid)
        p_hold = []
        for prefix in sorted(by_prefix):
            grp = sorted(by_prefix[prefix])
            rng_h.shuffle(grp)
            k = max(1, int(round(len(grp) * frac))) if len(grp) >= 3 else 0
            p_hold.extend(grp[:k])
        p_hold = sorted(p_hold)
        p_train = sorted(set(p_all) - set(p_hold))
        OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
        PSG_HOLDOUT_PATH.write_text(json.dumps(
            {"holdout": p_hold, "train": p_train, "seed": SPLIT_SEED, "frac": frac},
            indent=2, ensure_ascii=False), encoding="utf-8")
        dist = {}
        for sid in p_hold:
            dist[sid.split("_")[0]] = dist.get(sid.split("_")[0], 0) + 1
        print(f"PSG 홀드아웃 기록: {PSG_HOLDOUT_PATH} ({len(p_hold)}명 — 학습에 쓰지 않았다) "
              + "  ".join(f"{k} {v}명" for k, v in sorted(dist.items())))
        if not any(k in dist for k in ("BOAS", "C18")):
            print("⚠️ 홀드아웃에 호흡 보유 코호트(BOAS/C18)가 없습니다 — "
                  "`--subjects psg --mask-accel` 로 호흡 기여를 잴 수 없습니다.")
    else:
        p_train = p_all
    print(f"공동학습 분할: 가속도 train {len(a_train)} / val {len(a_val)} 명"
          f" / PSG train {len(p_train)} / holdout {len(p_hold)} 명")

    # 목표 도메인 검증셋 — pretrain 과 동일하게 sleep_accel fold 의 val 을 쓴다.
    target_val = None
    sa_subjects = list_subjects(SA_SUBJECTS)
    if sa_subjects:
        _, sa_val, _ = split_subjects(sa_subjects, folds=args.folds, fold_index=args.fold)
        target_val = (SA_SUBJECTS, sa_val)

    a_split = load_split(accel_dirs, a_train, args.context, args.stride,
                         not args.no_canonicalize)
    av_split = load_split(accel_dirs, a_val, args.context,
                          max(1, args.context // 4), not args.no_canonicalize)
    # ⚠️ PSG 에 자세 보정을 걸면 안 된다 — 앞 3채널을 중력 벡터로 보고 회전시킨다.
    p_split = load_split(psg_dirs, p_train, args.context, args.stride,
                         canonicalize=False)
    if a_split is None or av_split is None or p_split is None:
        raise SystemExit("학습 데이터가 비어 있습니다.")

    counts = np.bincount(a_split["y"], minlength=N_CLASSES)
    pcounts = np.bincount(p_split["y"], minlength=N_CLASSES)
    print("가속도 클래스: " + "  ".join(
        f"{n} {c:,}({c / counts.sum():.1%})" for n, c in zip(CLASS_NAMES, counts)))
    print("PSG 클래스:    " + "  ".join(
        f"{n} {c:,}({c / pcounts.sum():.1%})" for n, c in zip(CLASS_NAMES, pcounts)))

    tag = f"cotrain_{args.tag}" if args.tag else "cotrain"
    config = vars(args) | {"tag": tag, "norm_stats_source": "bidsleep",
                           "psg_norm_stats_source": "sleep_edf",
                           "train_subjects": a_train, "val_subjects": a_val,
                           "psg_subjects": p_train, "test_subjects": [],
                           "class_counts": counts.tolist()}
    run_dir = make_run_dir(tag, config)

    # 전이행렬 prior 는 두 소스를 합쳐 추정한다 — PSG 라벨이 훨씬 많고 품질도 좋다.
    init_transition = model_module.compute_transition_matrix(
        [a_split["y"], p_split["y"]], prior_weight=args.transition_prior)
    np.save(run_dir / "init_transition_matrix.npy", init_transition)
    # 시간 prior 는 **가속도 도메인**에서만 뽑는다(배포 도메인이 그쪽이다).
    time_prior, _ = compute_time_prior(a_split)
    np.save(run_dir / "time_prior.npy", time_prior)

    # ----------------------------------------------------------
    # 모델 조립 — 교사는 동결 가능, 학생은 증류용 logits 탭 노출
    # ----------------------------------------------------------
    bundle = model_module.build_cotrain_model(
        context_len=args.context, multiscale=not args.single_scale,
        init_transition_matrix=init_transition, align_dim=args.align_dim,
        freeze_teacher=False)  # 1단계에서는 False; 2단계에서 True 로 전환
    crf = bundle["crf"]
    # cotrain 은 사전학습 가중치를 쓰지 않으므로 자기지도 인코더가 그대로 적용된다.
    maybe_init_encoder(bundle["encoder"], args, has_pretrained=False)
    enc_n = bundle["encoder"].count_params()
    print(f"가속도 인코더 {enc_n:,} / PSG 인코더 {bundle['psg_encoder'].count_params():,}")

    stage_loss = make_stage_loss(
        crf, args.loss,
        compute_class_weights(a_split["y"]) if "weighted" in args.loss else None,
        args.lambda_crf, args.focal_gamma, args.label_smoothing)

    # 증류용 KL 손실 — 교사 soft-label 과 학생 logits 를 온도 스케일링으로 비교
    temperature = float(args.distill_temperature)
    distill_weight = float(args.distill_weight)
    align_weight = float(args.align_weight)

    def distill_kl_loss(y_true, y_pred):
        """y_pred: (B, T, N_CLASSES) 학생 logits; y_true: (B, T, N_CLASSES) 교사 soft-label.
        y_pred 에는 'stage' 키와 함께 'teacher_logits' 키가 붙어 있다."""
        student_logits = tf.cast(y_pred, tf.float32)
        teacher_logits = tf.cast(y_true, tf.float32)
        return model_module.distillation_kl_loss(teacher_logits, student_logits, temperature)

    # ----------------------------------------------------------
    # 1단계: PSG 교사 수렴
    # ----------------------------------------------------------
    print(f"\n{'='*60}")
    print(f"1단계: PSG 교사 수렴 ({args.epochs} 에폭)")
    print(f"{'='*60}")

    p_ds = make_dataset(p_split, psg_stats, args.context, args.batch, True, False,
                        input_prefix="psg_", with_hr=False,
                        hr_dropout=args.psg_scalar_dropout,
                        with_align=False)
    p_steps = max(1, len(p_split["starts"]) // args.batch)
    total_p = p_steps * args.epochs
    warmup_p = min(p_steps * 2, max(1, total_p // 5))
    print(f"LR 스케줄: peak {args.lr:g} / warmup {warmup_p} 스텝 / 전체 {total_p} 스텝")

    psg_sched = tf.keras.optimizers.schedules.CosineDecay(
        initial_learning_rate=args.lr * 0.1, decay_steps=total_p,
        warmup_target=args.lr, warmup_steps=warmup_p)
    psg_model = bundle["psg_model"]
    psg_model.compile(
        optimizer=tf.keras.optimizers.AdamW(learning_rate=psg_sched, weight_decay=1e-4, clipnorm=1.0),
        loss={"stage": stage_loss})
    psg_model.fit(p_ds, epochs=args.epochs, steps_per_epoch=p_steps,
                  shuffle=False, verbose=2)
    # 교사 가중치를 별도 파일에 저장
    teacher_w = run_dir / "teacher.weights.h5"
    bundle["psg_model"].save_weights(teacher_w)
    print(f"교사 가중치 저장: {teacher_w}")

    # ----------------------------------------------------------
    # 2단계: 교사 동결 후 학생 증류
    # ----------------------------------------------------------
    print(f"\n{'='*60}")
    print(f"2단계: 학생(가속도) 증류 — 교사 동결, KL 가중치 {distill_weight:g}, "
          f"온도 {temperature:g}, 정렬 가중치 {align_weight:g}")
    print(f"{'='*60}")

    # 교사를 동결
    model_module.set_teacher_trainable(bundle, False)
    print("교사 레이어 동결 완료")

    # ⚠️ `make_dataset`이 split["S"]를 None 으로 비우므로, 2단계에서 재사용할 수 없다.
    # 교사의 logits 분포는 **1단계 학습 직후** 계산해야 한다 — p_split["S"]가 아직 살아 있을 때.
    print("교사 logits 분포 계산 중...")
    psg_logits_model = bundle["psg_logits_model"]
    teacher_logits_all = []
    teacher_labels_all = []

    # PSG split 을 다시 로드하여 S 배열을 확보 (기존 p_split 의 S 는 이미 None)
    print("PSG split 재로드 중...")
    p_split_reload = load_split(psg_dirs, p_train, args.context, args.stride,
                                canonicalize=False)
    if p_split_reload is None:
        raise SystemExit("PSG split 재로드 실패")

    # 짝지은 KD 용으로 호흡·라벨·창 시작점의 **참조를 먼저 잡는다**. make_dataset 이
    # split 딕셔너리의 항목을 None 으로 비우지만(메모리 해제), 여기서 잡은 참조는 살아
    # 있다. X 는 잡지 않으므로 큰 배열은 예정대로 풀린다(호흡은 10MB 수준).
    paired_breath = p_split_reload["B"]
    paired_labels = p_split_reload["y"]
    paired_starts = p_split_reload["starts"]

    p_val_ds = make_dataset(p_split_reload, psg_stats, args.context, args.batch, False, False,
                            input_prefix="psg_", with_hr=False,
                            hr_dropout=0.0, with_align=False)
    for inputs, targets in p_val_ds:
        logits = psg_logits_model(inputs, training=False)
        labels = targets["stage"] if isinstance(targets, dict) else targets
        teacher_logits_all.append(logits.numpy())
        teacher_labels_all.append(labels.numpy())
    # PSG split 재로드용 메모리 해제
    p_split_reload = None

    teacher_logits_all = np.concatenate(teacher_logits_all, axis=0)  # (N, T, K)
    teacher_labels_all = np.concatenate(teacher_labels_all, axis=0)  # (N, T)
    print(f"교사 logits 분포 계산 완료: {teacher_logits_all.shape[0]} 에포크")

    # 클래스별 logits 통계(평균/분산) 계산.
    # ⚠️ 모양 규약: teacher_logits_all 은 (N, T, K), teacher_labels_all 은 (N, T) 이므로
    # `teacher_logits_all[mask]` 는 앞 두 축이 접혀 **(N_c, K)** 가 된다. 예전 코드는
    # 여기에 `[:, :, c]` 로 3축 인덱싱을 해 IndexError 로 죽었다. 소비처
    # `model.distribution_kl_loss` 는 `mean[c]`/`var[c]` 를 **클래스당 스칼라**로 쓰므로
    # (클래스 c 인 에포크에서 c 번째 logit 의 평균/분산) 하나씩만 있으면 된다.
    teacher_stats = {'mean': np.zeros((N_CLASSES,), dtype=np.float32),
                     'var': np.ones((N_CLASSES,), dtype=np.float32)}
    for c in range(N_CLASSES):
        mask = teacher_labels_all == c
        if mask.sum() > 0:
            class_logits = teacher_logits_all[mask][:, c]  # (N_c,)
            teacher_stats['mean'][c] = np.mean(class_logits)
            teacher_stats['var'][c] = np.var(class_logits) + 1e-9
            print(f"  {CLASS_NAMES[c]}: {mask.sum()} 에포크, "
                  f"mean logit {teacher_stats['mean'][c]:.3f} "
                  f"± {np.sqrt(teacher_stats['var'][c]):.3f}")
        else:
            print(f"  {CLASS_NAMES[c]}: 데이터 없음")

    # ----------------------------------------------------------
    # 짝지은 per-sample KD 데이터셋 (계획 2b)
    # ----------------------------------------------------------
    paired_ds, paired_n = (None, 0)
    paired_kd_weight = float(args.paired_kd_weight)
    if paired_kd_weight > 0.0:
        paired_ds, paired_n = make_paired_kd_dataset(
            paired_breath, paired_labels, paired_starts, teacher_logits_all,
            accel_stats, args.context, args.batch,
            min_quality=args.paired_kd_min_quality)
        if paired_ds is None:
            print("짝지은 KD 를 건너뜁니다 — 호흡 품질이 충분한 창이 없습니다 "
                  "(BOAS/Challenge 2018 을 빌드했는지 확인하세요)")
    paired_breath = paired_labels = paired_starts = None

    # 학생 데이터셋 — 교사 soft-label 을 타깃으로 사용
    # 교사가 PSG 데이터에 대한 soft-label 을 내보내고, 학생은 가속도 데이터에 대해
    # 같은 soft-label 분포를 따르도록 KL 손실로 학습한다.
    # PSG/가속도 에포크가 1:1 로 짝지어지지 않으므로, 배치 단위 증류 대신
    # 클래스 조건부 프로토타입 정렬(align) 과 학생의 자체 stage loss 를 함께 쓴다.
    a_ds = make_dataset(a_split, accel_stats, args.context, args.batch, True,
                        not args.no_augment, hr_dropout=args.hr_dropout,
                        breath_dropout=args.breath_dropout,
                        with_align=align_weight > 0)
    av_ds = make_dataset(av_split, accel_stats, args.context, args.batch, False, False,
                         with_align=align_weight > 0)

    # 정렬을 쓸 때만 프로토타입 버퍼를 만든다
    aligner = (PrototypeAligner(dim=args.align_dim, ema=args.align_ema)
               if align_weight > 0 else None)

    a_steps = max(1, len(a_split["starts"]) // args.batch)
    total_a = a_steps * args.epochs
    warmup_a = min(a_steps * 2, max(1, total_a // 5))
    print(f"LR 스케줄: peak {args.lr:g} / warmup {warmup_a} 스텝 / 전체 {total_a} 스텝")

    a_sched = tf.keras.optimizers.schedules.CosineDecay(
        initial_learning_rate=args.lr * 0.1, decay_steps=total_a,
        warmup_target=args.lr, warmup_steps=warmup_a)

    # ----------------------------------------------------------
    # 분포 단위 KL 증류 손실 — 교사 logits 분포를 학생이 따라오도록 강제
    # ----------------------------------------------------------
    # Keras compile()은 (y_true, y_pred) 서명의 손실만 지원하므로, teacher_stats를
    # 클로저로 받아 커스텀 손실 함수를 만든다. 학생의 logits는 accel_logits_model로
    # 추출하고, 이 손실은 학습 루프에서 직접 계산하여 총 손실에 더한다.
    teacher_stats_tf = {
        'mean': tf.constant(teacher_stats['mean'], dtype=tf.float32),
        'var': tf.constant(teacher_stats['var'], dtype=tf.float32)
    }

    def distribution_distill_loss(y_true, y_pred):
        """y_pred: (B, T, N_CLASSES) 학생 logits. teacher_stats 는 클래스별 logits 분포."""
        return model_module.distribution_kl_loss(y_pred, teacher_stats_tf, N_CLASSES)

    # 학생 logits 모델 — accel_model 의 stage 출력 대신 raw logits 를 뽑아 증류 손실에 쓴다
    accel_logits_model = bundle["accel_logits_model"]

    if aligner is not None:
        accel_model = bundle["accel_align_model"]
        accel_model.compile(
            optimizer=tf.keras.optimizers.AdamW(learning_rate=a_sched, weight_decay=1e-4, clipnorm=1.0),
            loss={"stage": stage_loss, "hr": masked_hr_loss,
                  "align": aligner.accel_align_loss},
            loss_weights={"stage": 1.0, "hr": args.hr_weight,
                          "align": align_weight})
    else:
        accel_model = bundle["accel_model"]
        accel_model.compile(
            optimizer=tf.keras.optimizers.AdamW(learning_rate=a_sched, weight_decay=1e-4, clipnorm=1.0),
            loss={"stage": stage_loss, "hr": masked_hr_loss},
            loss_weights={"stage": 1.0, "hr": args.hr_weight})

    print(f"KL 증류 손실 연결 완료 (가중치 {distill_weight:g})")

    val_cb = ValMacroF1(av_ds, crf)
    tgt_cb, target_ckpt = None, None
    if target_val is not None:
        tgt_split = load_split(target_val[0], target_val[1], args.context,
                               max(1, args.context // 4), not args.no_canonicalize)
        if tgt_split is not None:
            print(f"목표 도메인 검증: {len(target_val[1])}명 /"
                  f" {len(tgt_split['starts']):,} 윈도 (테스트셋 아님)")
            target_ckpt = run_dir / "model.target.weights.h5"
            tgt_cb = TargetDomainSelect(
                make_dataset(tgt_split, accel_stats, args.context, args.batch, False, False,
                             with_align=align_weight > 0),
                crf, target_ckpt)

    monitor = args.pretrain_monitor if tgt_cb is not None else "val_macro_f1"
    print(f"조기종료 감시 지표: {monitor} (patience {args.patience})")

    # ⚠️ 콜백은 **루프 밖에서 한 번** 만들고 `set_model` 을 직접 불러 준다.
    #
    # 실측 사고(2026-11-15): 여기는 fit() 이 아니라 손으로 돈 학습 루프라, Keras 가
    # 평소에 해 주는 `callback.set_model(model)` 을 **아무도 하지 않는다**. 그래서
    # `cb.on_epoch_end()` 안의 `self.model` 이 None 이고, 1라운드 끝에서
    #   TypeError: 'NoneType' object is not callable
    # 로 2단계(학생 증류)가 통째로 죽었다 — 교사를 12에폭 학습한 직후에.
    # 매 라운드 다시 만들던 것도 함께 고친다(AlignmentMonitor 의 내부 상태가
    # 라운드마다 리셋됐다).
    cbs = [val_cb] + ([tgt_cb] if tgt_cb is not None else [])
    if aligner is not None:
        cbs.append(AlignmentMonitor(aligner, bundle["accel_embed_model"], av_ds))
    for cb in cbs:
        cb.set_model(accel_model)

    best, best_round, waited, history = -2.0, -1, 0, []
    for rnd in range(args.epochs):
        print(f"\n=== 라운드 {rnd + 1}/{args.epochs} ===")

        # ----------------------------------------------------------
        # 커스텀 학습 스텝 — KL 증류 손실을 그래디언트에 포함
        # ----------------------------------------------------------
        # Keras fit()은 (y_true, y_pred) 서명의 손실만 지원하므로, teacher_stats를
        # 클로저로 받는 distribution_distill_loss는 직접 학습 루프에 통합해야 한다.
        distill_loss_history = []
        stage_loss_history = []

        @tf.function
        def train_step(inputs, targets):
            with tf.GradientTape() as tape:
                # 학생 logits 추출
                student_logits = accel_logits_model(inputs, training=True)
                # stage 손실
                stage_pred = accel_model(inputs, training=True)["stage"]
                stage_y = targets["stage"]
                stage_l = stage_loss(stage_y, stage_pred)
                stage_l = tf.reduce_mean(stage_l)
                # hr 손실
                hr_l = tf.constant(0.0)
                if "hr" in targets:
                    hr_pred = accel_model(inputs, training=True)["hr"]
                    hr_y = targets["hr"]
                    hr_l = masked_hr_loss(hr_y, hr_pred)
                    hr_l = tf.reduce_mean(hr_l)
                # align 손실
                align_l = tf.constant(0.0)
                if aligner is not None and "align" in targets:
                    align_pred = accel_model(inputs, training=True)["align"]
                    align_y = targets["align"]
                    align_l = aligner.accel_align_loss(align_y, align_pred)
                # KL 증류 손실 — 교사 logits 분포를 학생이 따라오도록
                distill_l = distribution_distill_loss(None, student_logits)
                # 총 손실
                total_loss = (stage_l +
                              args.hr_weight * hr_l +
                              align_weight * align_l +
                              distill_weight * distill_l)
            grads = tape.gradient(total_loss, accel_model.trainable_variables)
            # ⚠️ LR 스케줄을 손으로 전진시키지 않는다. 옵티마이저가 `learning_rate=a_sched`
            # 를 들고 있어 `apply_gradients` 가 optimizer.iterations 로 알아서 평가한다.
            # 예전 코드는 TF2 에 없는 `tf.train.get_or_create_global_step()` 을 불러
            # 이 경로가 실행되는 순간 AttributeError 로 죽었다.
            accel_model.optimizer.apply_gradients(
                zip(grads, accel_model.trainable_variables))
            return stage_l, hr_l, align_l, distill_l, total_loss

        # 짝지은 per-sample KD 스텝 (계획 2b).
        # 학생 입력은 PSG 피험자의 **호흡 6열**뿐이고 가속도 자리는 정규화된 0 이다.
        # 손실 = 금라벨 CE + 같은 에포크 교사 soft-label 의 KL(표준 KD).
        # 공유 td_breath / 공유 Bi-GRU 를 통해 학습되므로 폰 분기로 그대로 넘어간다.
        @tf.function
        def paired_step(inputs, targets):
            with tf.GradientTape() as tape:
                stage_pred = accel_model(inputs, training=True)["stage"]
                ce = tf.reduce_mean(stage_loss(targets["stage"], stage_pred))
                student_logits = accel_logits_model(inputs, training=True)
                kd = model_module.distillation_kl_loss(
                    targets["teacher_logits"], student_logits, temperature)
                # 가속도 쪽 모멘트 매칭(`--distill-weight`)과 **다른 가중치**를 쓴다 —
                # 이쪽은 짝이 맞는 진짜 KD 라 세기를 따로 조절해야 한다.
                total = ce + paired_kd_weight * kd
            grads = tape.gradient(total, accel_model.trainable_variables)
            accel_model.optimizer.apply_gradients(
                zip(grads, accel_model.trainable_variables))
            return ce, kd

        # 한 라운드(1 에폭) 학습
        step_count = 0
        for inputs, targets in a_ds.take(a_steps):
            stage_l, hr_l, align_l, distill_l, total_l = train_step(inputs, targets)
            distill_loss_history.append(float(distill_l))
            stage_loss_history.append(float(stage_l))
            step_count += 1
            if step_count % 10 == 0:
                print(f"  스텝 {step_count}/{a_steps} stage {stage_l.numpy():.4f} "
                      f"distill {distill_l.numpy():.4f} total {total_l.numpy():.4f}")

        # 짝지은 KD — 같은 라운드 안에서 **인터리브**한다.
        # 왜 별도 단계로 떼지 않는가: 공유 Bi-GRU 가 학습 대상이라, 가속도 배치가
        # 흐르지 않는 구간을 길게 두면 호흡 전용 입력(가속도 자리가 상수) 쪽으로
        # 치우친다. 같은 라운드에서 섞으면 그 드리프트가 생기지 않는다.
        if paired_ds is not None:
            n_paired = args.paired_kd_steps or max(1, a_steps // 4)
            ce_hist, kd_hist, k = [], [], 0
            for inputs, targets in paired_ds.take(n_paired):
                ce, kd = paired_step(inputs, targets)
                ce_hist.append(float(ce))
                kd_hist.append(float(kd))
                k += 1
                if k % 20 == 0:
                    print(f"  [짝지은KD] {k}/{n_paired} CE {ce.numpy():.4f} "
                          f"KD {kd.numpy():.4f}")
            if ce_hist:
                print(f"  [짝지은KD] 라운드 평균 CE {np.mean(ce_hist):.4f} / "
                      f"KD {np.mean(kd_hist):.4f}  (창 {paired_n:,}개 풀)")

        # 검증 — ⚠️ a_ds(학습셋)가 아니라 av_ds(검증셋)로 재야 한다.
        # 예전 코드는 학습셋을 평가해 "검증" 지표로 찍었다.
        hist = accel_model.evaluate(av_ds, verbose=0, return_dict=True)
        val_metrics = {k: float(v) for k, v in hist.items()}

        # 콜백 실행
        for cb in cbs:
            cb.on_epoch_end(rnd, val_metrics)

        # val_macro_f1 계산
        yt, yp = decode_dataset(accel_model, crf, av_ds)
        if yt is not None:
            from sklearn.metrics import f1_score
            val_f1 = float(f1_score(yt, yp, labels=list(range(N_CLASSES)),
                                    average="macro", zero_division=0))
            val_metrics["val_macro_f1"] = val_f1

        history.append({"round": rnd + 1,
                        **val_metrics,
                        "distill_loss": float(np.mean(distill_loss_history)),
                        "stage_loss": float(np.mean(stage_loss_history))})

        score = float(val_metrics.get(monitor, 0.0))
        if score > best:
            best, best_round, waited = score, rnd + 1, 0
            accel_model.save_weights(run_dir / "model.weights.h5")
            print(f"  ↑ {monitor} {score:.4f} 최고 — 저장")
        else:
            waited += 1
            print(f"  {monitor} {score:.4f} (최고 {best:.4f} @R{best_round}, 대기 {waited})")
            if waited >= args.patience:
                print(f"조기종료: {args.patience} 라운드 개선 없음")
                break

    (run_dir / "train_log.json").write_text(
        json.dumps(history, ensure_ascii=False, indent=2), encoding="utf-8")
    # 최고 라운드 가중치로 되돌린 뒤 산출물을 만든다(fit 은 restore_best 를 해 주지 않는다).
    if (run_dir / "model.weights.h5").exists():
        accel_model.load_weights(run_dir / "model.weights.h5")
    bundle["infer_model"].save(run_dir / "infer_model.keras")
    learned = np.exp(crf.log_transitions.numpy())
    np.save(run_dir / "transition_matrix.npy", learned / learned.sum(axis=1, keepdims=True))

    # pretrain 과 **같은 파일**을 남긴다 → finetune --pretrain-select 가 그대로 동작한다.
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    accel_model.save_weights(PRETRAIN_WEIGHTS)
    print(f"\n공동학습 가중치 저장(가속도 val 기준): {PRETRAIN_WEIGHTS}")
    if target_ckpt is not None and Path(target_ckpt).exists():
        shutil.copyfile(target_ckpt, PRETRAIN_WEIGHTS_TARGET)
        PRETRAIN_SELECTION_PATH.write_text(json.dumps(
            {"subjects": list(target_val[1]), "fold": args.fold, "folds": args.folds},
            indent=2, ensure_ascii=False), encoding="utf-8")
        print(f"공동학습 가중치 저장(목표 도메인 kappa 기준): {PRETRAIN_WEIGHTS_TARGET}")
    print(f"산출물: {run_dir}")
    return run_dir



# sleep_accel 로 파인튜닝하고 테스트 피험자를 평가한다(주 경로).
def run_finetune(args, fold_index):
    subjects = list_subjects(SA_SUBJECTS)
    if not subjects:
        raise SystemExit(f"{SA_SUBJECTS} 에 새 포맷 데이터가 없습니다. "
                         f"먼저: python make_dataset.py migrate --source sleep_accel")
    # 파인튜닝 기본값: 낮은 LR + 인코더 동결. 둘 다 사전학습 표현을 보존하기 위한 것이고,
    # CLI 로 명시하면 그 값을 존중한다(--lr, --no-freeze).
    if args.lr == PEAK_LR and not args.no_pretrain:
        args.lr = FINETUNE_LR
    if not args.no_freeze and not args.no_pretrain:
        args.freeze_encoder = True
    # ⚠️ 체크포인트는 **배포 조건(심박 없음)** 지표로 고른다. 폰에는 심박 소스가 없으므로
    # 심박이 켜진 검증 지표로 고르면 배포에서 쓰지 않는 능력으로 모델을 고르는 셈이다.
    # 사용자가 --pretrain-monitor 를 명시하면 그 값을 존중한다.
    if args.pretrain_monitor == "val_macro_f1":
        args.pretrain_monitor = "val_nohr_macro_f1"

    splits = split_subjects(subjects, folds=args.folds, fold_index=fold_index)
    tag = f"{args.tag or 'ft'}_fold{fold_index}of{args.folds}"
    # 어느 사전학습 체크포인트를 쓸지 고른다. bid = bidsleep val 기준,
    # target = sleep_accel 검증 kappa 기준(기본).
    chosen = PRETRAIN_WEIGHTS_TARGET if args.pretrain_select == "target" else PRETRAIN_WEIGHTS
    # ⚠️ --no-pretrain 이면 체크포인트를 아예 쓰지 않으므로 존재 검사를 하면 안 된다.
    # (기본값을 target 으로 올리면서 이 가드가 --no-pretrain 까지 막아 버렸다.)
    if not args.no_pretrain and args.pretrain_select == "target" and not chosen.exists():
        raise SystemExit(f"{chosen} 이 없습니다. pretrain/cotrain 을 먼저 돌리거나 "
                         f"--pretrain-select bid 또는 --no-pretrain 을 쓰세요.")
    init = None if args.no_pretrain else str(chosen)

    # ⚠️ 테스트셋 누수 검사. target 체크포인트는 sleep_accel 일부 피험자로 골랐으므로,
    # 그 피험자가 이 fold 의 테스트셋이면 "테스트셋을 보고 고른 모델"을 테스트셋으로
    # 평가하는 셈이 된다. 실측: 기본 설정(사전학습 --fold 0)에서 fold 1 이 6명 전원 겹쳤다.
    overlap = []
    if init is not None and args.pretrain_select == "target" and PRETRAIN_SELECTION_PATH.exists():
        sel = json.loads(PRETRAIN_SELECTION_PATH.read_text(encoding="utf-8"))
        overlap = sorted(set(splits[2]) & set(sel.get("subjects", [])))
        if overlap:
            msg = (f"체크포인트 선택셋과 fold {fold_index} 테스트셋이 {len(overlap)}명 겹칩니다: "
                   f"{', '.join(overlap)}")
            if not args.allow_selection_overlap:
                raise SystemExit(
                    f"{msg}" + chr(10) +
                    "이 fold 의 수치는 테스트셋 누수로 무효입니다. 해결책:" + chr(10) +
                    "  1) --pretrain-select bid 로 평가하거나" + chr(10) +
                    f"  2) python train.py pretrain --fold {fold_index} 로 이 fold 전용 "
                    "체크포인트를 만들거나" + chr(10) +
                    "  3) 누수를 알고도 기록만 할 거면 --allow-selection-overlap")
            print(f"⚠️⚠️ {msg}" + chr(10) +
                  "⚠️⚠️ --allow-selection-overlap 으로 강행합니다. 이 수치는 보고에 쓸 수 없습니다.")
    args.selection_overlap = overlap

    # 학습 전용 추가 소스 — val/test 는 건드리지 않는다.
    train_ids, val_ids, test_ids_split = splits
    directories = [SA_SUBJECTS]
    names = [n.strip().lower() for n in args.extra_train_sources.split(",") if n.strip()]
    unknown = [n for n in names if n not in EXTRA_TRAIN_SOURCES]
    if unknown:
        raise SystemExit("--extra-train-sources 에 모르는 소스: " + ", ".join(unknown)
                         + " / 가능: " + ", ".join(EXTRA_TRAIN_SOURCES))
    # ⚠️ 홀드아웃 누수 차단(2026-11-25 발견). 예전엔 extra 소스를 **통째로** 붙여서
    # bidsleep 홀드아웃 9명과 바이어스 튜닝용 val 까지 파인튜닝 학습셋에 들어갔다 —
    # v8 의 bid 홀드아웃 macro 0.563 은 학습에 쓴 피험자로 잰 값이었다.
    # cotrain 이 기록한 bidsleep_holdout.json 의 holdout·val 을 제외한다(재계산하지 않는다 —
    # 집합이 조용히 바뀌면 평가와 어긋난다). 파일이 없으면 누수를 막을 수 없으니 멈춘다.
    reserved = set()
    if any(EXTRA_TRAIN_SOURCES[n] == BID_SUBJECTS for n in names if n in EXTRA_TRAIN_SOURCES):
        if not BIDSLEEP_HOLDOUT_PATH.exists():
            raise SystemExit("bidsleep 을 extra 소스로 쓰려면 " + str(BIDSLEEP_HOLDOUT_PATH)
                             + " 가 필요합니다(cotrain 이 기록). 없으면 홀드아웃이 학습에 섞입니다.")
        hold = json.loads(BIDSLEEP_HOLDOUT_PATH.read_text(encoding="utf-8"))
        reserved = set(hold.get("holdout", [])) | set(hold.get("val", []))
    for name in names:
        d = EXTRA_TRAIN_SOURCES[name]
        extra = list_subjects(d) if d.exists() else []
        n_all = len(extra)
        extra = [s for s in extra if s not in reserved]
        if n_all != len(extra):
            print(name + " " + str(n_all) + "명 중 홀드아웃·검증 " + str(n_all - len(extra))
                  + "명 제외(bidsleep_holdout.json)")
        if not extra:
            print("경고: " + name + " 에 쓸 수 있는 피험자가 없습니다 - 건너뜁니다 (" + str(d) + ")")
            continue
        # sid 접두어가 소스마다 달라(SA_/BID_/NCL_/WISDM_) 겹칠 일이 없지만,
        # 혹시 겹치면 sleep_accel 쪽이 이기도록 뒤에 붙인다(subject_dir_map 이 앞을 우선).
        before = len(train_ids)
        train_ids = list(train_ids) + [s for s in extra if s not in set(train_ids)]
        directories.append(d)
        print("학습셋에 " + name + " " + str(len(train_ids) - before) + "명 추가")
    if names:
        print("학습 피험자 합계 " + str(len(train_ids)) + "명 "
              "(검증 " + str(len(val_ids)) + " / 테스트 " + str(len(test_ids_split)) + "명은 "
              "sleep_accel 그대로 - 직전 실행과 비교 가능)")
    splits = (train_ids, val_ids, test_ids_split)

    run_dir, bundle, test_ids = run_training(directories, splits, args, tag, init)

    # 테스트 평가는 postprocess.py 가 담당한다(규칙 엔진·후처리 비교까지 한 곳에서).
    import postprocess
    # 측정으로 확정된 운영 설정으로 평가한다 — metrics.json 이 배포 설정과 같아야
    # fold 집계(`postprocess.py summarize`)가 의미 있는 수치를 낸다.
    # ⚠️ drop_hr=True 가 기본이다. 폰은 심박을 못 보내므로 심박 있는 수치를 기본으로
    # 찍으면 배포 판정이 낙관적으로 오염된다(실측 0.5201 vs 0.4184).
    # 클래스 바이어스는 **검증 피험자로만** 맞춘다(evaluate_run 안에 val∩test 누수 가드가 있다).
    # 왜 켜는가(실측): 사후확률 진단의 oracle F1 이 REM +0.31~0.38, Deep +0.17~0.37 남아
    # 있었는데, 이 경로가 bias 를 넘기지 않아 그 여유를 한 번도 회수하지 않았다.
    postprocess.evaluate_run(run_dir, SA_SUBJECTS, test_ids, args.context,
                             canonicalize=not args.no_canonicalize,
                             decode_temperature=args.decode_temperature,
                             use_viterbi=(args.eval_viterbi == "on"),
                             time_prior_strength=args.eval_time_prior,
                             drop_hr=not args.eval_with_hr,
                             class_bias=(None if args.class_bias == "none"
                                         else args.class_bias),
                             val_ids=splits[1],
                             bias_objective=args.bias_objective,
                             label="_nohr" if not args.eval_with_hr else "_withhr")
    return run_dir


def main():
    # 네 가지 명령: pretrain(bidsleep) / cotrain(+PSG) / ssl(WISDM 자기지도) / finetune.
    p = argparse.ArgumentParser(description="수면 단계 모델 학습")
    p.add_argument("command", choices=["pretrain", "cotrain", "ssl", "finetune"])
    p.add_argument("--tag", default=None)
    p.add_argument("--fold", type=int, default=0)
    p.add_argument("--folds", type=int, default=5)
    p.add_argument("--fold-loop", action="store_true", help="0..folds-1 전부 순서대로")
    p.add_argument("--context", type=int, default=CONTEXT_LEN, help="컨텍스트 에포크 수(H4 ablation)")
    p.add_argument("--stride", type=int, default=1, help="학습 윈도 stride")
    p.add_argument("--batch", type=int, default=BATCH_SIZE)
    p.add_argument("--epochs", type=int, default=EPOCHS)
    p.add_argument("--patience", type=int, default=PATIENCE)
    p.add_argument("--lr", type=float, default=PEAK_LR)
    p.add_argument("--loss", default="ce",
                   choices=["ce", "weighted_ce", "focal", "weighted_focal"],
                   help="H1 ablation. 기본 ce — 논문 실측에서 가중치/focal 이 더 나빴다")
    p.add_argument("--lambda-crf", type=float, default=LAMBDA_CRF, help="H2 ablation")
    p.add_argument("--focal-gamma", type=float, default=FOCAL_GAMMA)
    p.add_argument("--label-smoothing", type=float, default=LABEL_SMOOTHING)
    p.add_argument("--breath-dropout", type=float, default=0.5,
                   help="학습 중 **창 단위**로 호흡 6열을 통째로 끄는 확률(심박과 같은 장치). "
                        "초음파 호흡은 켜져 있거나 꺼져 있거나이므로 한 모델이 두 조건을 "
                        "다 처리해야 한다. 0 으로 떨구면 품질 열도 0 이 되어 모델의 게이트가 "
                        "지우므로, '호흡 없는 밤'의 입력과 정확히 같은 값이 된다. "
                        "⚠️ 현재 **가속도 소스에는 호흡 데이터가 없어 B 가 전부 0** 이라 "
                        "이 값은 사실상 무효다 — 자가 수집이나 가속도+호흡 데이터가 "
                        "들어오는 시점에 의미를 갖는다. PSG 분기에는 걸지 않는다(그쪽이 "
                        "호흡 매핑을 **배우는** 곳이다).")
    p.add_argument("--hr-dropout", type=float, default=0.5,
                   help="학습 중 **창 단위**로 심박 스칼라를 통째로 끄는 확률. "
                        "**기본 0.5 = 절반은 보고 절반은 못 본다** → 하나의 모델이 "
                        "'워치 있음'과 '워치 없음' 두 조건을 다 처리한다. "
                        "`hr_available` 플래그가 그 둘을 구분해 준다. "
                        "값의 변천과 근거(전부 실측): "
                        "0.3 → 심박 의존을 못 막았다. 0.3 으로 학습한 배포 모델이 심박 있는 "
                        "테스트셋에서 macro F1 0.5201 인데 심박만 끄면 **0.4184** 로 "
                        "떨어졌고(Light 0.592→0.472 / REM 0.492→0.343), 폰에는 심박이 "
                        "없었으므로 보고 수치가 폰에서 나오지 않는 숫자였다. "
                        "1.0 → 그래서 아예 안 보게 했다(폰 전용 모델). "
                        "0.5 → 이제 Health Connect 로 워치 심박이 들어오므로 두 조건을 "
                        "다 학습한다. 심박 특징이 2열에서 **6열**로 늘어 가치가 커졌다 "
                        "(GBDT 실측 macro F1 0.2963 → 0.4533, bidsleep 40명 162,546 에포크). "
                        "⚠️ 평가는 `--no-hr` 과 `--eval-with-hr` **두 수치를 나란히** 낸다")
    p.add_argument("--distill-weight", type=float, default=2.0,
                   help="cotrain 전용. KL 증류 손실 가중치. 교사 soft-label 과 학생 logits 의 "
                        "KL 발산에 곱해지는 계수다. 높을수록 학생이 교사 분포를 더 따르지만, "
                        "학생의 자체 stage loss 가 밀려나면 수렴이 느려진다 (기본값 2.0)")
    p.add_argument("--distill-temperature", type=float, default=3.0,
                   help="cotrain 전용. 증류 온도. 높을수록 soft-label 이 평탄해져 클래스 간 "
                        "상대 관계가 더 부드럽게 전달된다. 1.0 이면 일반 CE 와 같다 (기본값 3.0)")
    p.add_argument("--align-weight", type=float, default=0.2,
                   help="cotrain 전용. 잠재공간 정렬 손실의 가중치. 0 이면 끈다. "
                        "가속도 분기의 클래스별 임베딩 평균을 **저장된 PSG 프로토타입**"
                        "쪽으로 당긴다 — 분류 헤드를 공유해도 두 인코더가 64차원의 "
                        "서로 다른 영역을 쓰면 공유부가 양쪽 어디에도 안 맞는 타협을 "
                        "배우기 때문이다(실측 H13: 공동학습이 0.4704 → 0.4119)")
    p.add_argument("--align-dim", type=int, default=model_module.ALIGN_DIM,
                   help="정렬 전용 투영 차원. 배포 모델 경로에 들어가지 않으므로 "
                        "바꿔도 .tflite 입출력은 그대로다")
    p.add_argument("--ppg-distill-weight", type=float, default=0.0,
                   help="cotrain 전용. PPG 교사 KL 증류 손실 가중치. 0 이면 PPG 증류를 "
                        "건너뜀(기본값). PPG 데이터셋(예: MESA)이 확보되면 1.0~2.0 으로 "
                        "설정해 심박 기반 수면 분류 지식을 가속도 모델에 전이한다. "
                        "PPG 교사의 클래스별 logits 분포를 학생이 따라오도록 강제한다")
    p.add_argument("--align-ema", type=float, default=0.9,
                   help="PSG 프로토타입 EMA 계수. 1 에 가까울수록 과거를 오래 기억한다. "
                        "PSG 라운드가 가속도 라운드보다 적게 돌 수 있어 기본을 높게 뒀다")
    p.add_argument("--psg-scalar-dropout", type=float, default=0.2,
                   help="cotrain 전용. PSG 분기의 EEG·EOG·EMG 파생 스칼라를 창 단위로 "
                        "끄는 확률. PSG 스칼라만으로 로지스틱 회귀가 kappa 0.51 을 내므로 "
                        "그대로 두면 공유 Bi-GRU 가 시퀀스 구조 대신 스칼라를 베껴 쓴다")
    p.add_argument("--hr-weight", type=float, default=HR_LOSS_WEIGHT,
                   help="심박 보조 과제 가중치. 0 이면 보조 과제 없음")
    p.add_argument("--transition-prior", type=float, default=1000.0)
    p.add_argument("--single-scale", action="store_true",
                   help="멀티스케일을 끄고 커널 101 하나만(논문 반증 검증용)")
    p.add_argument("--no-augment", action="store_true")
    p.add_argument("--no-canonicalize", action="store_true", help="자세 보정 끄기(ablation)")
    p.add_argument("--no-pretrain", action="store_true", help="사전학습 가중치를 쓰지 않는다")
    p.add_argument("--freeze-encoder", action="store_true",
                   help="에포크 인코더를 동결하고 시퀀스 모델만 학습(논문 2편이 권하는 2단계 전략)")
    p.add_argument("--no-freeze", action="store_true",
                   help="파인튜닝에서도 인코더를 함께 학습(동결 기본값을 끈다)")
    p.add_argument("--class-bias", default="auto",
                   help="finetune 테스트 평가의 클래스 바이어스. 'auto'=검증 피험자로 "
                        "좌표상승 탐색(기본), 'none'=쓰지 않음")
    # ⚠️ 기본값 min_f1 → combined(2026-11-25). v8 fold 모델 4개로 디코딩만 바꿔 잰 실측
    # (ml/experiments/decode_gate.py, sleep_accel 테스트·심박 없음): min_f1 0.451 →
    # combined 0.501(Light 0.476→0.598). min_f1 은 최소 클래스를 올리려고 Light 를 팔았다.
    p.add_argument("--bias-objective", choices=["min_f1", "macro", "combined"], default="combined",
                   help="--class-bias auto 의 목표. combined=0.7*macro+0.3*min(기본), "
                        "min_f1 은 최소 클래스 F1 만, macro 는 macro F1 만 본다")
    p.add_argument("--allow-skip-mismatch", action="store_true",
                   help="사전학습 체크포인트에 모양이 안 맞는 레이어가 있어도 강행한다. "
                        "그 레이어는 랜덤 초기화로 남으므로 보고용 수치로 쓰면 안 된다")
    p.add_argument("--unfreeze-epoch", type=int, default=0,
                   help="0 이면 끄기. N>0 이면 1단계(인코더 동결)를 N 에폭 돌린 뒤 "
                        "인코더를 풀고 --unfreeze-lr 로 2단계를 이어서 돌린다")
    p.add_argument("--unfreeze-lr", type=float, default=2e-5,
                   help="인코더 해제 후 2단계 peak LR. 동결 LR 보다 훨씬 낮아야 "
                        "사전학습 표현이 1에폭에 지워지지 않는다")
    p.add_argument("--psg-holdout-frac", type=float, default=0.1,
                   help="cotrain 에서 PSG 코호트의 몇 %%를 홀드아웃으로 뺄지(0 이면 전원 학습). "
                        "이 홀드아웃이 **호흡 분기와 짝지은 KD 의 기여를 재는 유일한 "
                        "평가셋**이다 — 가속도 소스는 호흡 6열이 전부 0 이라 품질 게이트가 "
                        "지워서 headline 지표에 원리적으로 나타나지 않는다")
    p.add_argument("--max-steps-per-epoch", type=int, default=0,
                   help="에폭당 스텝 상한(0 이면 무제한 = 풀 1회 통과). "
                        "--extra-train-sources 를 쓰면 **반드시 지정해야 한다** — "
                        "newcastle+bidsleep 을 더하면 에폭당 3,437 스텝이 되어 fold 당 "
                        "약 13시간이다. T4 기준 권장 500 (20에폭에 fold 당 38분). "
                        "첫 에폭의 ms/step 이 195 보다 크면 그 비율로 내린다")
    p.add_argument("--paired-kd-weight", type=float, default=1.0,
                   help="cotrain 2단계에서 **짝지은 per-sample KD** 를 켠다(0 이면 끔). "
                        "BOAS/Challenge 2018 은 같은 밤·같은 에포크에 EEG 와 호흡벨트를 "
                        "함께 기록하므로 호흡 쪽은 모멘트 매칭이 아니라 표준 KD 가 "
                        "성립한다. 가속도 쪽은 짝이 없어 모멘트 매칭을 유지한다")
    p.add_argument("--paired-kd-steps", type=int, default=0,
                   help="라운드당 짝지은 KD 스텝 수. 0 이면 가속도 스텝의 1/4")
    p.add_argument("--paired-kd-min-quality", type=float, default=0.1,
                   help="짝지은 KD 에 쓸 창의 최소 평균 호흡 품질. sleep_edf 는 호흡이 "
                        "1Hz(SC)/없음(ST)이라 B 가 0 이고, 그런 창은 게이트가 지워 "
                        "기울기가 0 이면서 스텝만 먹으므로 버린다")
    p.add_argument("--extra-train-sources", default="",
                   help="파인튜닝 **학습셋에만** 덧붙일 소스(쉼표 구분): "
                        + ", ".join(EXTRA_TRAIN_SOURCES) + ". "
                        "val/test 는 sleep_accel 그대로라 직전 실행과 수치가 직접 "
                        "비교된다. 예: --extra-train-sources newcastle,bidsleep "
                        "(학습 피험자 18~19명 -> 85명대). 정규화 통계는 sleep_accel "
                        "것을 그대로 쓴다 — 테스트 시점 정규화를 바꾸지 않기 위해서다")
    p.add_argument("--allow-selection-overlap", action="store_true",
                   help="체크포인트 선택셋과 테스트셋이 겹쳐도 강행한다. 그 fold 의 수치는 "
                        "테스트셋 누수라 보고에 쓸 수 없고, summarize 가 기본적으로 제외한다")
    p.add_argument("--ssl-noise", type=float, default=0.3,
                   help="ssl 전용. 디노이징 오토인코더가 입력에 섞는 가우시안 잡음 std "
                        "(정규화 후 기준). 너무 작으면 항등함수를 배우고 크면 신호가 묻힌다")
    p.add_argument("--init-encoder", action="store_true",
                   help="pretrain/cotrain 에서 WISDM 자기지도 인코더로 시작한다. "
                        "WISDM 은 일상활동이라 수면과 에포크 내부 움직임이 약 12배 다르다 — "
                        "효과는 보장되지 않으니 켠 run 과 끈 run 을 반드시 비교할 것")
    p.add_argument("--psg-weight", type=float, default=1.0,
                   help="cotrain 전용. 라운드당 PSG 스텝 = 가속도 스텝 × 이 값. "
                        "1.0=균등, 0.5=PSG 절반. PSG 가 공유부를 너무 지배하면 낮춘다")
    p.add_argument("--pretrain-monitor",
                   choices=["val_macro_f1", "val_nohr_macro_f1", "target_kappa"],
                   default="val_macro_f1",
                   help="사전학습 조기종료 감시 지표. target_kappa 는 sleep_accel 검증셋 "
                        "kappa 를 본다 — 실측에서 20에폭 중 ep3 가 정점이고 이후 회복하지 "
                        "않으므로(0.213 → 0.098) 30분이 약 8분으로 줄어든다. 기본값은 "
                        "기존 재현성을 위해 val_macro_f1")
    p.add_argument("--pretrain-select", choices=["bid", "target"], default="target",
                   help="파인튜닝에 쓸 사전학습 체크포인트. bid=bidsleep val macroF1 기준, "
                        "target=sleep_accel 검증 kappa 기준(**기본**). "
                        "target=sleep_accel 검증 kappa 기준. 두 기준의 순위가 실측에서 "
                        "뒤집혔으므로(bidsleep val 0.5312>0.5233 인데 테스트 kappa "
                        "0.1804<0.1934) 비교해 보고 고를 것")
    p.add_argument("--eval-only", action="store_true",
                   help="학습을 건너뛰고 사전학습 가중치 그대로 평가(기준선 측정용)")
    p.add_argument("--eval-viterbi", choices=["on", "off"], default="on",
                   help="평가 시 Viterbi 사용 여부. **--eval-time-prior 와 세트로 쓴다.** "
                        "시간 prior 가 0 이면 Viterbi 가 REM 을 통째로 지운다(실측: 전 run 에서 "
                        "REM F1 0.000). prior 가 하단을 받쳐 주면 Viterbi 는 수면주기 제약에 "
                        "맞춰 경로만 다듬는다. ⚠️ 단 prior 0.5 에서는 끄는 쪽이 나은 측정도 "
                        "있었다(fold 0: voff 0.4704 vs von 0.4512). 체크포인트마다 다르므로 "
                        "postprocess.py 로 on/off 를 반드시 스윕해 확정할 것")
    p.add_argument("--eval-with-hr", action="store_true",
                   help="평가에서 심박 열을 **살려** 둔다. 기본은 끈 상태(폰 조건)다. "
                        "같은 .tflite 가 심박 있으면 macro F1 0.5201, 없으면 0.4184 였으므로 "
                        "두 수치를 섞으면 안 된다. 이 플래그는 '웨어러블을 붙이면 얼마나 "
                        "되는가'를 따로 보고할 때만 쓴다 — 배포 판정에는 쓰지 않는다")
    p.add_argument("--eval-time-prior", type=float, default=0.5,
                   help="평가 시 시간 prior 세기. 기본 0.5 — strength 에 대해 단봉이고 "
                        "0 / 0.5 / 0.75 / 1.0 = 0.1516 / 0.2170 / 0.2119 / 0.2046")
    p.add_argument("--decode-temperature", type=float, default=1.0,
                   help="전이행렬 평탄화 온도. REM 이 Viterbi 에 지워질 때 1.5~2.0 을 쓴다. "
                        "학습 후 postprocess.py 로 스윕할 수 있어 여기서 정할 필요는 없다")
    args = p.parse_args()

    # --init-encoder 는 maybe_init_encoder 에서 **하드 실패**한다. 그 호출은 4GB 를
    # 읽은 **뒤**에 있어서, 여기서 미리 걸러 주지 않으면 몇 분을 기다린 끝에 죽는다.
    if getattr(args, "init_encoder", False) and not SSL_ENCODER_WEIGHTS.exists():
        raise SystemExit(f"--init-encoder 를 줬는데 {SSL_ENCODER_WEIGHTS} 가 없습니다."
                         f" 먼저 'python train.py ssl --epochs 20' 을 돌리거나,"
                         f" --init-encoder 를 빼고 실행하세요.")

    if args.command == "pretrain":
        run_pretrain(args)
    elif args.command == "cotrain":
        run_cotrain(args)
    elif args.command == "ssl":
        run_ssl(args)
    else:
        folds = range(args.folds) if args.fold_loop else [args.fold]
        for f in folds:
            run_finetune(args, f)


if __name__ == "__main__":
    main()

"""TFLite 변환 — 배포 모델(.keras) → sleep_model.tflite + meta.json + Kotlin 리터럴.

배포 모델의 입력은 2개다:
  raw_input    (1, CONTEXT, 1500, 4)  원시 가속도 x/y/z + tilt (정규화 후)
  scalar_input (1, CONTEXT, 19)       에포크 스칼라 특징 (정규화 후)
                                      12~17번은 심박 파생 6열, 18번은 호흡 주기성이다.
                                      워치(Health Connect)가 있으면 심박이 채워지고,
                                      초음파 호흡 측정이 활성화되면 호흡 주기성이 채워진다.
출력은 (1, CONTEXT, 4) 소프트맥스 확률이다. 앱은 마지막 에포크의 분포만 읽는다.

CRF 는 .tflite 그래프에 들어가지 않는다 — 여기서 Softmax 만 씌운다. 전이 제약은 기기 쪽
`SleepHypnogramDecoder` 가 걸고, 그 디코더가 쓸 행렬을 이 스크립트가 Kotlin 리터럴로 출력한다.
"""
import argparse
import json
import tempfile
from pathlib import Path

import numpy as np
import tensorflow as tf

import model as model_module
from preprocess import (
    BREATH_FEATURE_NAMES,
    CONTRACT_VERSION,
    N_BREATH,
    CLASS_NAMES,
    LEGACY_ACCEL_NORM_STATS_PATH,
    N_SCALARS,
    RAW_CHANNELS,
    SCALAR_NAMES,
    WINDOW,
    norm_stats_path,
    to_kotlin_array,
)

BASE_DIR = Path(__file__).resolve().parent.parent
OUTPUT_DIR = BASE_DIR / "output"
TFLITE_PATH = OUTPUT_DIR / "sleep_model.tflite"


# 가장 최근 run 디렉터리의 배포 모델을 찾는다.
def find_default_model(filename="infer_model.keras"):
    # output/<run>/infer_model.keras 를 전부 모아 **수정시각 내림차순**으로 정렬한다.
    candidates = sorted(OUTPUT_DIR.glob(f"*/{filename}"),
                        key=lambda p: p.stat().st_mtime, reverse=True)
    # ⚠️ "가장 최근"이 곧 "배포할 모델"은 아니다 — --eval-only run 이 더 최근일 수 있다.
    # 그래서 배포 변환 때는 --model 로 명시하는 것을 권장한다(가이드에도 적어 두었다).
    return candidates[0] if candidates else None


# Keras 3 는 Functional.input_names 를 제거했다 — 입력 텐서 이름으로 대체한다.
def input_names(keras_model):
    # 텐서에 name 속성이 있으면 그걸 쓰고, 없으면 순번으로 대체한다(메타데이터 기록용이라
    # 이름이 정확하지 않아도 변환 자체는 영향받지 않는다).
    return [getattr(t, "name", f"input_{i}") for i, t in enumerate(keras_model.inputs)]


# 로짓 모델을 소프트맥스 확률 모델로 감싼다(앱 쪽 사용 편의).
def wrap_with_softmax(keras_model):
    inputs = keras_model.inputs                      # 원본 입력 텐서를 그대로 재사용한다
    logits = keras_model(inputs)                     # 학습 모델의 출력은 로짓이다
    # 앱은 확률을 기대하므로 Softmax 를 **그래프 안에** 넣는다. 기기 쪽에서 따로 지수/정규화를
    # 하면 수치가 미묘하게 달라지고, 디코더가 쓰는 확률과 어긋날 수 있다.
    return tf.keras.Model(inputs, tf.keras.layers.Softmax(name="probs")(logits))


# TFLite 로 변환해 저장하고 입출력 메타데이터를 .meta.json 으로 남긴다.
def convert_and_save(full_model, tflite_path, metadata, context_len):
    """변환 경로 선택에 두 가지 함정이 있다(둘 다 실측으로 확인했다):

    1. `from_keras_model` 은 Bi-GRU 에서 변환 자체가 실패한다 — `'tf.TensorListReserve' op
       requires element_shape to be static`. 배치가 None 이라 RNN 루프의 TensorArray 요소
       shape 이 동적이기 때문이다. 앱은 배치 1로 추론하므로 **배치를 1로 고정**해 해결한다.
    2. `from_concrete_functions` 는 변환은 되지만 **가중치를 상수로 굽지 않고 리소스 변수
       (READ_VARIABLE)로 남긴다** — 런타임이 그걸 못 찾아 추론 결과가 쓰레기값이 된다
       (전부 1인 Dense(3) 에 [1,2,3,4] 를 넣어 10 이 아니라 -2.5e37 이 나오는 것으로 확인).

    그래서 Keras 3 의 공식 경로인 **ExportArchive → SavedModel → from_saved_model** 을 쓴다.
    입력 서명으로 배치를 고정하면서 변수도 상수로 구워진다.
    """
    # CLI 의 --out 은 문자열로 들어온다. 기본값만 Path 라 지금까지 드러나지 않았다.
    tflite_path = Path(tflite_path)
    with tempfile.TemporaryDirectory() as tmp:
        saved_dir = str(Path(tmp) / "saved_model")
        archive = tf.keras.export.ExportArchive()
        archive.track(full_model)
        archive.add_endpoint(
            name="serve",
            fn=lambda raw_input, scalar_input, breath_input: full_model(
                [raw_input, scalar_input, breath_input], training=False),
            input_signature=[
                tf.TensorSpec((1, context_len, WINDOW, RAW_CHANNELS), tf.float32,
                              name="raw_input"),
                tf.TensorSpec((1, context_len, N_SCALARS), tf.float32, name="scalar_input"),
                # 호흡 6열. 초음파가 꺼진 밤은 전부 0 을 보내면 품질 열이 0 이 되어
                # 모델 안의 게이트가 호흡 임베딩을 통째로 지운다.
                tf.TensorSpec((1, context_len, N_BREATH), tf.float32, name="breath_input"),
            ],
        )
        archive.write_out(saved_dir)

        converter = tf.lite.TFLiteConverter.from_saved_model(saved_dir)
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
        tflite_model = converter.convert()

    tflite_path.parent.mkdir(parents=True, exist_ok=True)
    tflite_path.write_bytes(tflite_model)
    meta_path = tflite_path.with_suffix(".meta.json")
    meta_path.write_text(json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"저장: {tflite_path}  ({len(tflite_model) / 1024:.0f} KB)")
    print(f"저장: {meta_path}")


# 학습된 전이행렬을 Kotlin SleepStageTransitions.DEFAULT_MATRIX 리터럴로 출력한다.
def print_kotlin_transition_matrix(matrix):
    print("\n→ SleepStageTransitions.kt 의 DEFAULT_MATRIX 를 아래로 교체하세요:\n")
    print("    val DEFAULT_MATRIX: Array<FloatArray> = arrayOf(")
    # 행 = 이전 단계, 열 = 다음 단계. 주석으로 행의 의미를 달아 붙여넣은 뒤에도 읽히게 한다.
    for i, row in enumerate(matrix):
        vals = ", ".join(f"{v:.6f}f" for v in row)
        print(f"        floatArrayOf({vals}), // {CLASS_NAMES[i]} ->")
    print("    )")
    print("// (Deep<->REM 은 Kotlin 쪽 maskImpossible 이 다시 0으로 눌러 주므로 그대로 붙여넣어도 됩니다)")


# 학습셋에서 추정한 시간대별 prior 를 Kotlin 리터럴로 출력한다.
#
# 왜 중요한가: 기기 디코더가 오랫동안 시간 prior 를 **전혀 걸지 않았다**. 그건 tp=0 설정과
# 같고 실측상 가장 나쁜 조합이다(fold 0: macro F1 0.3456 / REM F1 0.000 vs tp0.5 의
# 0.4704 / 0.350). 표를 안 내보내면 앱은 생리적 방향만 담은 폴백 상수를 계속 쓴다.
def print_kotlin_time_prior(run_dir):
    path = Path(run_dir) / "time_prior.npy"
    if not path.exists():
        print(f"{chr(10)}⚠️ 시간 prior 가 없습니다({path}) — 앱은 폴백 상수를 씁니다.")
        return
    table = np.load(path)
    print(f"{chr(10)}→ SleepStageTransitions.kt 의 DEFAULT_TIME_PRIOR 를 아래로 교체하세요:{chr(10)}")
    print("    val DEFAULT_TIME_PRIOR: Array<FloatArray> = arrayOf(")
    # 행 = 밤 경과 1시간 버킷, 열 = 클래스 배수. 주석으로 시간대를 달아 읽히게 한다.
    for i, row in enumerate(table):
        vals = ", ".join(f"{v:.6f}f" for v in row)
        print(f"        floatArrayOf({vals}), // {i}~{i + 1}h")
    print("    )")


# 검증셋으로 찾은 클래스 바이어스를 Kotlin 리터럴로 출력한다.
#
# 값은 `postprocess.py evaluate --class-bias auto` 가 metrics.json 에 남긴다.
# ⚠️ **검증셋으로 맞춘 값만** 쓴다(class_bias_source == "val_tuned"). 테스트셋으로 맞춘
# 값을 앱에 넣으면 보고 수치가 낙관적으로 오염된 상태로 배포하는 것이다.
def print_kotlin_class_bias(run_dir):
    """앱에 넣을 클래스 바이어스와 **그 바이어스가 전제하는 디코딩 설정**을 함께 찍는다.

    왜 이렇게 까다로운가(실측으로 두 번 당했다):
      1) 예전 구현은 `metrics*.json` 중 **알파벳 마지막** val_tuned 파일을 집었다.
         심박 있는 조건의 파일이 섞이면 그걸 집어, 폰에서 나오지 않는 설정이 앱에 박힌다.
         → `drop_hr=True` 인 파일만 본다.
      2) 바이어스는 **Viterbi 설정과 짝**이다. 같은 run·같은 바이어스인데
         viterbi off 면 최소클래스 0.4222, on 이면 0.2466 이었다. 바이어스만 베껴
         가면 디코딩 체인이 어긋난다. → 파일명에서 설정을 읽어 같이 찍는다.
      3) 고르는 기준은 macro 가 아니라 **최소 클래스 F1** 이다. 목표가 "전 단계 F1" 이고,
         macro 기준으로 고른 [1, 0, 0.25, 0.75] 는 Light 를 0.005 로 무너뜨렸다.
    """
    cands = []
    for path in sorted(Path(run_dir).glob("metrics*.json")):
        doc = json.loads(path.read_text(encoding="utf-8"))
        if not doc.get("class_bias") or doc.get("class_bias_source") != "val_tuned":
            continue
        # ⚠️ 폰 조건(심박 없음)으로 맞춘 것만 후보다.
        if not doc.get("drop_hr"):
            continue
        final = (doc.get("variants") or {}).get("final")
        if not final:
            continue
        per = final["per_class_f1"]
        cands.append((min(per.values()), final["macro_f1"], path.name,
                      doc["class_bias"], doc.get("eval_subjects_dir"), per))
    if not cands:
        print(f"{chr(10)}ℹ️ 심박 없는 조건에서 검증셋으로 맞춘 클래스 바이어스가 없습니다 — "
              f"앱은 0(끔)을 씁니다.{chr(10)}"
              f"   만들려면: postprocess.py evaluate --run-dir <run> --no-hr --class-bias auto")
        return
    # train.py --bias-objective 기본(combined = 0.7*macro + 0.3*min)과 같은 기준으로 고른다.
    # 예전엔 최소 클래스 F1 최대를 골라 Light 를 판 바이어스가 앱에 들어갔다(2026-11-25 실측).
    min_f1, macro, name, bias, eval_set, per = max(cands, key=lambda c: (0.7 * c[1] + 0.3 * c[0], c[1]))
    vals = ", ".join(f"{v:.6f}f" for v in bias)
    # 파일명 접미사에서 디코딩 설정을 되읽는다 — 예: _T1_a0_tp0.5_voff_bias_nohr_bid
    viterbi_off = "_voff" in name
    tp = next((seg[2:] for seg in name.split("_") if seg.startswith("tp")), "0.5")
    print(f"{chr(10)}→ SleepStageTransitions.kt 의 DEFAULT_CLASS_BIAS 를 아래로 교체하세요:")
    print(f"   근거 파일 {name}  (평가셋 {eval_set} / 심박 없음)")
    print(f"   최소 클래스 F1 {min_f1:.4f} / macro {macro:.4f}  |  "
          + "  ".join(f"{k} {v:.3f}" for k, v in per.items()) + chr(10))
    print(f"    val DEFAULT_CLASS_BIAS = floatArrayOf({vals})")
    print("    // 순서: " + " / ".join(CLASS_NAMES))
    print(f"{chr(10)}   ⚠️ 이 바이어스는 아래 설정을 **함께** 전제한다 — 하나만 베끼면 어긋난다:")
    print(f"       TIME_PRIOR_STRENGTH = {tp}f")
    print(f"       Viterbi {'끈다' if viterbi_off else '켠다'}"
          f"  (SleepHypnogramDecoder 의 USE_VITERBI = {str(not viterbi_off).lower()})")
    if len(cands) > 1:
        print(f"{chr(10)}   (후보 {len(cands)}개 중 최소클래스 기준 최고를 골랐다. 전체:)")
        for c in sorted(cands, key=lambda c: -c[0]):
            print(f"       최소 {c[0]:.4f} / macro {c[1]:.4f}  {c[2]}")


# 정규화 상수를 Kotlin 리터럴로 출력한다(학습마다 갱신해야 하는 값).
def print_kotlin_norm_constants(source=None):
    stats_path = norm_stats_path(source) if source else LEGACY_ACCEL_NORM_STATS_PATH
    if not stats_path.exists() and not source:
        stats_path = norm_stats_path("sleep_accel")
    if not stats_path.exists():
        print(f"\n⚠️ 정규화 통계가 없어 상수를 출력하지 못했습니다: {stats_path}")
        return
    stats = np.load(stats_path, allow_pickle=True).item()
    print("\n→ SleepStageClassifier.kt 의 정규화 상수를 아래로 교체하세요:\n")
    # 이름은 Kotlin 쪽 상수명과 **정확히** 같아야 한다 — preprocess.check_kotlin_parity 가
    # 이 이름으로 .kt 파일을 읽어 값이 어긋났는지 검사한다.
    for name, key in (("RAW_CHANNEL_MEAN", "x_mean"), ("RAW_CHANNEL_STD", "x_std"),
                      ("SCALAR_MEAN", "s_mean"), ("SCALAR_STD", "s_std")):
        print("        " + to_kotlin_array(name, stats[key]))


# 배포 모델 하나를 TFLite 로 변환하는 전체 경로.
def convert_model(model_path=None, tflite_path=TFLITE_PATH):
    # --model 이 있으면 그걸, 없으면 가장 최근 run 을 쓴다.
    model_path = Path(model_path) if model_path else find_default_model()
    if model_path is None or not model_path.exists():
        print(f"Error: 변환할 모델을 찾지 못했습니다 (검색: {OUTPUT_DIR}/*/infer_model.keras)")
        return
    print(f"변환 대상: {model_path}")

    # CRF 는 커스텀 레이어라 custom_objects 로 알려 줘야 역직렬화된다.
    # compile=False — 옵티마이저/손실은 변환에 필요 없고 로딩만 느려진다.
    trained = tf.keras.models.load_model(
        model_path, compile=False,
        custom_objects={"TransitionCRF": model_module.TransitionCRF},
    )
    # 컨텍스트 길이는 모델 자신에게 묻는다(하드코딩하면 train.py 와 어긋날 수 있다).
    context_len = int(trained.inputs[0].shape[1])

    # RNN 을 펼친(unroll) 사본으로 다시 조립해 가중치만 옮긴다. 펼치면 그래프에 제어흐름이
    # 전혀 남지 않아 기기 런타임에서 가장 안전하다(60KB 더 커지는 대가는 싸다).
    # 학습 설정은 train.py 가 남긴 config.json 에서 읽는다 — 레이어 이름을 들여다보는 것보다
    # 안전하고, 없으면 멀티스케일 기본값으로 가되 아래 가중치 검사가 불일치를 잡는다.
    config_path = model_path.parent / "config.json"
    multiscale = True
    norm_stats_source = None
    if config_path.exists():
        cfg = json.loads(config_path.read_text(encoding="utf-8"))
        multiscale = not cfg.get("single_scale", False)
        norm_stats_source = cfg.get("norm_stats_source")
        print(f"설정: multiscale={multiscale} (config.json)")
    export_bundle = model_module.build_sleep_model(
        context_len=context_len, multiscale=multiscale, dropout=0.0, unroll=True,
    )
    keras_model = export_bundle["infer_model"]
    # 가중치를 **개수와 모양이 모두 같을 때만** 옮긴다. 하나라도 어긋나면 조립 설정이
    # 학습과 다르다는 뜻이므로(예: single_scale 불일치) 조용히 넘어가지 않고 멈춘다.
    src, dst = trained.get_weights(), keras_model.get_weights()
    if len(src) != len(dst) or any(a.shape != b.shape for a, b in zip(src, dst)):
        print(f"Error: 가중치 구조 불일치 (학습 {len(src)}개 / 내보내기 {len(dst)}개)")
        return
    keras_model.set_weights(src)

    # 옮긴 가중치가 실제로 같은 출력을 내는지 확인한다(조립 순서가 어긋나면 여기서 걸린다).
    probe = [np.random.randn(2, context_len, WINDOW, RAW_CHANNELS).astype(np.float32),
             np.random.randn(2, context_len, N_SCALARS).astype(np.float32),
             # 호흡은 품질 열을 1 로 둬야 게이트가 열려 **그 경로까지** 검증된다.
             # 0 으로 두면 호흡 가중치가 틀려도 출력이 같아 검사를 통과한다.
             np.concatenate([
                 np.random.rand(2, context_len, N_BREATH - 1).astype(np.float32),
                 np.ones((2, context_len, 1), np.float32)], axis=-1)]
    a = trained(probe, training=False).numpy()
    b = keras_model(probe, training=False).numpy()
    max_diff = float(np.abs(a - b).max())
    if max_diff > 1e-4:
        print(f"Error: unroll 사본의 출력이 다릅니다 (최대차 {max_diff:.2e})")
        return
    print(f"unroll 사본 가중치 이식 완료 (출력 최대차 {max_diff:.2e})")

    # 로짓 → 확률. 기기는 확률을 바로 받는다.
    full_model = wrap_with_softmax(keras_model)

    # 앱이 입출력 계약을 확인할 수 있도록 메타데이터를 .meta.json 으로 함께 남긴다.
    # CONTRACT_VERSION 과 scalar_names 를 포함해 Kotlin 이 불일치 시 명시적 실패할 수 있게 한다.
    stats_path_used = norm_stats_path(norm_stats_source) if norm_stats_source else None
    metadata = {
        # 3: 스칼라 19열 / 4: 호흡 6열(breath_input) 추가 — 입력 텐서가 3개가 됐다.
        "contract_version": CONTRACT_VERSION,
        "inputs": [
            {"name": name, "shape": [int(d) if d is not None else 1 for d in t.shape]}
            for name, t in zip(input_names(keras_model), keras_model.inputs)
        ],
        "output": {"name": "probs",
                   "shape": [int(d) if d is not None else 1 for d in full_model.output_shape]},
        "scalar_names": list(SCALAR_NAMES),
        "breath_feature_names": list(BREATH_FEATURE_NAMES),
        "class_names": CLASS_NAMES,
        "context_len": context_len,
    }
    # 정규화 통계를 함께 기록해 Kotlin 이 상수 검증을 할 수 있게 한다.
    if stats_path_used and stats_path_used.exists():
        stats = np.load(stats_path_used, allow_pickle=True).item()
        metadata["norm_stats"] = {
            "x_mean": stats["x_mean"].tolist(),
            "x_std": stats["x_std"].tolist(),
            "s_mean": stats["s_mean"].tolist(),
            "s_std": stats["s_std"].tolist(),
        }

    # 학습된 CRF 전이행렬. **.tflite 그래프에는 들어가지 않는다** — 기기 쪽
    # SleepHypnogramDecoder 가 쓰도록 메타데이터와 Kotlin 리터럴로 따로 내보낸다.
    transition_path = model_path.parent / "transition_matrix.npy"
    transition = np.load(transition_path) if transition_path.exists() else None
    if transition is not None:
        metadata["transition_matrix"] = transition.tolist()

    convert_and_save(full_model, tflite_path, metadata, context_len)
    print("\n입력 텐서:")
    for item in metadata["inputs"]:
        print(f"  {item['name']}: {item['shape']}")
    print(f"출력: {metadata['output']['name']} {metadata['output']['shape']}")

    print_kotlin_norm_constants(norm_stats_source)
    if transition is not None:
        print_kotlin_transition_matrix(transition)
    else:
        print(f"\n⚠️ 전이행렬이 없습니다({transition_path}) — 앱은 생리학적 prior 기본값을 씁니다.")
    # 기기 디코더가 파이썬 체인과 같은 결과를 내려면 **상수 3종이 모두** 필요하다.
    print_kotlin_time_prior(model_path.parent)
    print_kotlin_class_bias(model_path.parent)


def main():
    # 인자는 둘뿐이다 — 무엇을 변환할지(--model)와 어디에 쓸지(--out).
    p = argparse.ArgumentParser(description="배포 모델 → TFLite 변환")
    p.add_argument("--model", default=None, help="변환할 .keras 경로(생략 시 가장 최근 run)")
    p.add_argument("--out", default=None, help="출력 .tflite 경로")
    args = p.parse_args()
    convert_model(args.model, Path(args.out) if args.out else TFLITE_PATH)


if __name__ == "__main__":
    main()

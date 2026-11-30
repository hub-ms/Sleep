"""호흡 피처 6열의 파이썬 ↔ Kotlin 일치 fixture 를 만든다.

앱의 `BreathFeatureExtractor`(shared/src/commonMain/.../util/BreathFeatureExtractor.kt)는
`preprocess.build_breath_features` 를 옮긴 것이다. 이 스크립트는 합성 호흡 파형 몇 가지에서 파이썬이 낸
값을 Kotlin 테스트 소스(BreathParityFixture.kt)로 내보낸다. 식을 바꾸면 이 스크립트를 다시 돌린다.

    python ml/script/export_breath_fixture.py

입력은 8Hz(BREATH_FS) 로 만든다 — 파이썬은 8Hz 이하 입력을 데시메이션 없이 그대로 쓰고, 앱도 8Hz 로
내린 파형을 넣으므로 필터·스펙트럼·피크 검출 단계가 1:1 로 대조된다.
"""

import pathlib
import sys

import numpy as np
from scipy import signal as sps

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from preprocess import (  # noqa: E402
    BREATH_FS,
    BREATH_HI_HZ,
    BREATH_LO_HZ,
    BREATH_FEATURE_NAMES,
    build_breath_features,
)

OUT = (pathlib.Path(__file__).resolve().parents[2]
       / "shared/src/commonTest/kotlin/com/soundsleeper/app/util/BreathParityFixture.kt")

FS = float(BREATH_FS)
N_EPOCHS = 12                 # 6분. 첫 에포크는 창(60초)이 다 차기 전이라 짧은 창 경로도 확인된다.
N = int(N_EPOCHS * 30 * FS)   # 2880 샘플


def signals():
    rng = np.random.default_rng(20261124)
    t = np.arange(N) / FS
    regular = np.sin(2 * np.pi * 0.25 * t) + 0.05 * rng.standard_normal(N)
    # 호흡수가 0.18~0.35Hz 사이를 오가고 진폭도 흔들리는 불규칙 호흡(REM 비슷)
    inst_f = 0.26 + 0.08 * np.sin(2 * np.pi * t / 47.0) + 0.02 * rng.standard_normal(N).cumsum() / np.sqrt(N)
    phase = 2 * np.pi * np.cumsum(inst_f) / FS
    irregular = (1 + 0.4 * np.sin(2 * np.pi * t / 23.0)) * np.sin(phase) + 0.1 * rng.standard_normal(N)
    noise = rng.standard_normal(N)
    flat = np.zeros(N)
    # 오프셋·느린 드리프트가 있어도 6열이 같아야 한다(스케일·오프셋 불변).
    offset = 1000.0 + 3.0 * regular + 0.002 * t
    # 측정이 3분에서 끝난 짧은 신호 — 뒤 에포크는 0 이어야 한다.
    short = regular[: N // 2].copy()
    return {
        "REGULAR": regular,
        "IRREGULAR": irregular,
        "NOISE": noise,
        "FLAT": flat,
        "OFFSET": offset,
        "SHORT": short,
    }


def fmt_signal(x):
    return ",".join(f"{v:.6f}" for v in x)


def main():
    sos = sps.butter(4, [BREATH_LO_HZ / (FS / 2), BREATH_HI_HZ / (FS / 2)], btype="band", output="sos")
    lines = [
        "package com.soundsleeper.app.util",
        "",
        "/**",
        " * `ml/script/export_breath_fixture.py` 가 생성한 파일 — 직접 수정하지 마세요.",
        " *",
        " * 합성 호흡 파형(8Hz)과 파이썬 `build_breath_features` 가 낸 에포크별 6열.",
        f" * 열 순서: {list(BREATH_FEATURE_NAMES)}",
        " * 파형은 JVM 메서드 크기 제한 때문에 배열 리터럴 대신 쉼표로 이은 문자열로 둔다.",
        " */",
        "object BreathParityFixture {",
        f"    const val N_EPOCHS = {N_EPOCHS}",
        "",
        "    /** scipy 가 설계한 대역통과 SOS. 앱의 BreathFeatureExtractor.SOS 와 같아야 한다. */",
        "    val SOS: Array<DoubleArray> = arrayOf(",
    ]
    for row in sos:
        lines.append("        doubleArrayOf(" + ", ".join(repr(float(v)) for v in row) + "),")
    lines += ["    )", ""]
    names = []
    for name, sig in signals().items():
        sig = np.round(sig, 6)  # 문자열로 내보낼 값과 파이썬이 계산한 값이 정확히 같도록 먼저 반올림한다.
        feats = build_breath_features(sig, FS, N_EPOCHS)
        names.append(name)
        lines.append(f'    const val SIGNAL_{name} = "{fmt_signal(sig)}"')
        lines.append(f"    val EXPECTED_{name}: Array<FloatArray> = arrayOf(")
        for row in feats:
            lines.append("        floatArrayOf(" + ", ".join(f"{float(v):.9g}f" for v in row) + "),")
        lines.append("    )")
        lines.append("")
    lines.append("    /** (이름, 파형 문자열, 기대 피처) */")
    lines.append("    val CASES: List<Triple<String, String, Array<FloatArray>>> = listOf(")
    for name in names:
        lines.append(f'        Triple("{name}", SIGNAL_{name}, EXPECTED_{name}),')
    lines.append("    )")
    lines.append("}")
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {OUT} ({len(names)} cases)")


if __name__ == "__main__":
    main()

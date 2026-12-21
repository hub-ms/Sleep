# -*- coding: utf-8 -*-
"""초음파(연속파) 도플러 기반 비접촉 호흡 감지 — 실현 가능성 프로토타입.

기법: 스피커로 순음(carrier, 기본 18kHz)을 계속 틀고 마이크로 동시에 녹음한다.
가슴이 움직이면(호흡) 반사파의 위상이 미세하게 변하는데, 그 위상을 복조해서
0.1~0.5Hz(호흡수 6~30회/분) 대역만 걸러내면 호흡 파형이 나온다 — 음파 레이더(소나)의
원리와 같다(ApneaApp, SleepMonitor 등 선행 연구와 동일 계열 기법).

이 파일은 ml/ 학습 파이프라인(make_dataset.py 등)과 무관한 **독립 프로토타입**이다.
검증되면 별도로 Kotlin(SensorBridge/SleepFeatureBuilder)에 이식한다.

사용법:
    python ultrasonic_breath_sensing.py selftest          # 합성 신호로 복조 알고리즘 검증
    python ultrasonic_breath_sensing.py record --seconds 20  # 실제 스피커+마이크로 녹음+분석
    python ultrasonic_breath_sensing.py analyze <raw.npy>    # 저장된 녹음을 다시 분석
"""
import argparse
import pathlib

import numpy as np
from scipy import signal

OUT_DIR = pathlib.Path(__file__).resolve().parent.parent / "output" / "ultrasonic_proto"

FS = 48000          # 샘플레이트(Hz). 18kHz 캐리어를 나이퀴스트 여유 있게 담는다.
CARRIER_HZ = 18000  # 반가청 영역 순음. 노트북 스피커/마이크가 실제로 재생/수신 가능한지는
                     # record 모드에서 스펙트로그램으로 확인한다(하드웨어마다 롤오프가 다르다).
BREATH_LO_HZ = 0.1   # 6 회/분
BREATH_HI_HZ = 0.6   # 36 회/분 — 여유 있게 넓게 잡는다.


def _playrec_raw(play_signal: np.ndarray) -> np.ndarray:
    """재생하면서 동시에 녹음한다. **WASAPI 독점(exclusive) 모드를 먼저 시도**한다.

    실측: 공유 모드(기본 장치)로는 가만히 있는 순음이 주파수와 무관하게(18kHz든
    12kHz든) 거의 다 지워지는데 처프(스윕)는 멀쩡히 들어왔다 — 이건 Windows 오디오
    엔진이 공유 모드에서 강제로 끼워 넣는 처리(노이즈 억제 계열 APO)가 "변화 없는
    톤"만 골라 지우는 전형적인 패턴이다. 독점 모드는 그 처리 체인을 건너뛰고
    앱이 하드웨어를 직접 잡으므로, 같은 테스트가 독점 모드에서 살아나는지가
    진단의 핵심이다. 독점 모드가 실패하면(다른 앱이 장치를 쓰는 중 등) 공유 모드로
    자동 폴백한다.
    """
    import sounddevice as sd

    try:
        wasapi_out = next(
            i for i, d in enumerate(sd.query_devices())
            if d["hostapi"] == next(
                h for h in range(len(sd.query_hostapis())) if sd.query_hostapis(h)["name"] == "Windows WASAPI"
            ) and d["max_output_channels"] > 0
        )
        wasapi_in = next(
            i for i, d in enumerate(sd.query_devices())
            if d["hostapi"] == next(
                h for h in range(len(sd.query_hostapis())) if sd.query_hostapis(h)["name"] == "Windows WASAPI"
            ) and d["max_input_channels"] > 0
        )
        settings = sd.WasapiSettings(exclusive=True)
        rec = sd.playrec(
            play_signal, samplerate=FS, channels=1, dtype="float32",
            device=(wasapi_in, wasapi_out),
            extra_settings=(settings, settings),
        )
        sd.wait()
        print(f"  (WASAPI 독점 모드로 재생/녹음: out#{wasapi_out}, in#{wasapi_in})")
        return rec[:, 0].astype(np.float64)
    except Exception as e:
        print(f"  (WASAPI 독점 모드 실패({e!r}) — 기본 장치/공유 모드로 폴백)")
        rec = sd.playrec(play_signal, samplerate=FS, channels=1, dtype="float32")
        sd.wait()
        return rec[:, 0].astype(np.float64)


def quadrature_demod(x: np.ndarray, fs: int, fc: float) -> np.ndarray:
    """녹음 x 에서 캐리어 fc 주변의 복소 베이스밴드 신호를 뽑는다(I/Q 복조).

    x * exp(-j*2*pi*fc*t) 로 캐리어를 0Hz 로 내린 뒤 저역통과하면, 캐리어 근처의
    아주 작은 도플러 편이(가슴 움직임)만 복소수(진폭+위상)로 남는다.
    """
    n = np.arange(len(x))
    ref = np.exp(-1j * 2 * np.pi * fc * n / fs)
    mixed = x * ref
    # 캐리어 대역폭보다 훨씬 좁게(±50Hz) 저역통과 — 그 안에 도플러 편이가 다 들어간다.
    sos = signal.butter(4, 50, btype="low", fs=fs, output="sos")
    baseband = signal.sosfiltfilt(sos, mixed)
    return baseband


def extract_breath_phase(baseband: np.ndarray, fs: int) -> np.ndarray:
    """베이스밴드 복소 신호의 위상(라디안)을 풀어서(unwrap) 호흡대역만 걸러낸다.

    위상 변화 = 반사 경로 길이 변화 ∝ 가슴벽 변위. 진폭이 아니라 위상을 쓰는 이유는
    같은 변위라도 위상 민감도가 진폭보다 훨씬 커서(파장의 일부 변위에도 위상이 크게
    돈다) 미세한 호흡 움직임에 더 잘 반응하기 때문이다.
    """
    phase = np.unwrap(np.angle(baseband))
    sos = signal.butter(4, [BREATH_LO_HZ, BREATH_HI_HZ], btype="bandpass", fs=fs, output="sos")
    breath = signal.sosfiltfilt(sos, phase)
    return breath


def dominant_breath_rate(breath: np.ndarray, fs: int) -> float:
    """호흡대역 신호의 주 주파수를 피크로 찾아 분당 호흡수로 돌려준다.

    🐛 처음엔 nperseg=fs*10(10초 세그먼트)으로 뒀더니 주파수 분해능이 0.1Hz(=6회/분)
    밖에 안 돼서, 합성 셀프테스트(진짜 15회/분)가 가장 가까운 bin인 12회/분으로
    찍혔다. 세그먼트를 길게(최대 60초) 잡아 분해능을 1회/분 안쪽으로 좁힌다 —
    대신 평균화 구간이 줄어 잡음에 더 민감해지지만, 지금 목적은 "피크 주파수가
    맞는가"이지 잡음 강건성이 아니다.
    """
    freqs, psd = signal.welch(breath, fs=fs, nperseg=min(len(breath), fs * 60))
    band = (freqs >= BREATH_LO_HZ) & (freqs <= BREATH_HI_HZ)
    if not np.any(band):
        return float("nan")
    peak_freq = freqs[band][np.argmax(psd[band])]
    return peak_freq * 60.0


def compute_breathing_regularity(breath: np.ndarray, fs: int) -> float:
    """호흡 파형 하나의 주기성을 0~1 스칼라로 계산한다.

    자기상관(self-correlation)을 계산하고 호흡 대역(0.1~0.6Hz)에서
    가장 높은 피크의 정규화 값을 돌려준다. 값이 1 에 가까울수록 호흡이
    규칙적이고, 0 에 가까울수록 무작위 신호다.

    preprocess.py 의 build_breath_regularity 와 같은 계산이지만,
    이 함수는 단일 에포크(한 조각)를 처리한다.

    Returns:
        0~1 사이의 호흡 주기성 값. 신호가 너무 짧으면 0.0.
    """
    if len(breath) < 10:
        return 0.0

    seg = breath - breath.mean()
    power = (seg ** 2).sum()
    if power < 1e-12:
        return 0.0

    autocorr = np.correlate(seg, seg, mode='full')
    autocorr = autocorr[autocorr.shape[0] // 2:]  # 지연 0 이상만
    autocorr = autocorr / autocorr[0]  # 정규화

    # 호흡 대역(0.1~0.6Hz)에 해당하는 지연 범위
    lag_lo = int(1.0 / BREATH_HI_HZ * fs)
    lag_hi = int(1.0 / BREATH_LO_HZ * fs)
    lag_hi = min(lag_hi, len(autocorr) - 1)

    if lag_hi > lag_lo:
        peak = autocorr[lag_lo:lag_hi + 1].max()
        return float(np.clip(peak, 0.0, 1.0))
    return 0.0


def plot_result(raw: np.ndarray, breath: np.ndarray, fs: int, title: str, out_png: pathlib.Path,
                 carrier_hz: float = CARRIER_HZ):
    import matplotlib
    import matplotlib.pyplot as plt
    import platform
    if platform.system() == "Windows":
        plt.rcParams["font.family"] = "Malgun Gothic"
    plt.rcParams["axes.unicode_minus"] = False

    t = np.arange(len(breath)) / fs
    rate = dominant_breath_rate(breath, fs)

    fig, axes = plt.subplots(3, 1, figsize=(10, 9), dpi=140)

    # ① 캐리어 주변 스펙트로그램 — 도플러 사이드밴드가 실제로 보이는지 눈으로 확인.
    f, tt, Sxx = signal.spectrogram(raw, fs=fs, nperseg=4096, noverlap=3584)
    band = (f > carrier_hz - 200) & (f < carrier_hz + 200)
    axes[0].pcolormesh(tt, f[band] - carrier_hz, 10 * np.log10(Sxx[band] + 1e-12), shading="auto")
    axes[0].set_ylabel("캐리어 대비 주파수 (Hz)")
    axes[0].set_title(f"{title}\n① 캐리어({carrier_hz:.0f}Hz) 주변 스펙트로그램 — 도플러 흔들림이 보이면 신호 있음")

    # ② 복조된 호흡 위상 파형
    axes[1].plot(t, breath, lw=1)
    axes[1].set_ylabel("위상(rad), 호흡대역")
    axes[1].set_title(f"② 복조된 호흡 파형 — 추정 호흡수 {rate:.1f}회/분")
    axes[1].set_xlabel("시간(초)")

    # ③ 호흡대역 파워 스펙트럼 — 뚜렷한 피크가 있으면 주기적 신호(=호흡 가능성)
    # dominant_breath_rate 와 같은 분해능(최대 60초 세그먼트)을 써야 ②에 찍힌 숫자와
    # 이 그래프의 피크 위치가 어긋나지 않는다.
    freqs, psd = signal.welch(breath, fs=fs, nperseg=min(len(breath), fs * 60))
    band2 = (freqs >= 0) & (freqs <= 1.0)
    axes[2].plot(freqs[band2] * 60, psd[band2])
    axes[2].axvspan(BREATH_LO_HZ * 60, BREATH_HI_HZ * 60, color="orange", alpha=0.15, label="호흡대역(6~36/분)")
    axes[2].set_xlabel("분당 횟수")
    axes[2].set_ylabel("파워")
    axes[2].set_title("③ 호흡대역 파워 스펙트럼")
    axes[2].legend()

    fig.tight_layout()
    out_png.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(out_png)
    print(f"저장: {out_png}")
    print(f"추정 호흡수: {rate:.1f} 회/분")
    return rate


def cmd_selftest():
    """실제 하드웨어 없이, 합성 신호로 복조 파이프라인 자체가 맞는지 검증한다.

    진짜 호흡수(f_breath_true)를 알고 있는 가짜 신호를 만들어 파이프라인에 통과시키고,
    복조로 되찾은 호흡수가 진짜 값과 맞는지 비교한다. 여기서 틀리면 하드웨어 이전에
    알고리즘 자체가 틀린 것이다.
    """
    seconds = 90  # 길게 잡아야 Welch 주파수 분해능이 1회/분 안쪽으로 들어온다.
    n = seconds * FS
    t = np.arange(n) / FS

    f_breath_true = 15.0 / 60.0  # 분당 15회
    phase_mod_amplitude = 0.4    # 라디안. 아주 미세한 위상 변조(실제 반사파 느낌의 크기)

    # 가짜 "반사파": 캐리어 + 호흡으로 인한 위상 변조 + 잡음(SNR -20dB 근처, 실제 환경 유사)
    true_phase = phase_mod_amplitude * np.sin(2 * np.pi * f_breath_true * t)
    clean = np.cos(2 * np.pi * CARRIER_HZ * t + true_phase)
    noise = np.random.default_rng(0).normal(0, 0.3, n)
    synthetic = clean + noise

    baseband = quadrature_demod(synthetic, FS, CARRIER_HZ)
    breath = extract_breath_phase(baseband, FS)
    recovered_rate = dominant_breath_rate(breath, FS)
    true_rate = f_breath_true * 60

    print(f"진짜 호흡수(합성): {true_rate:.1f} 회/분")
    print(f"복조로 되찾은 호흡수: {recovered_rate:.1f} 회/분")
    err = abs(recovered_rate - true_rate)
    print(f"오차: {err:.2f} 회/분  {'✓ 파이프라인 정상' if err < 1.0 else '✗ 복조 실패 — 알고리즘 점검 필요'}")

    plot_result(synthetic, breath, FS, "합성 신호 셀프테스트 (진짜 15회/분)",
                OUT_DIR / "selftest.png", carrier_hz=CARRIER_HZ)
    return err < 1.0


def cmd_record(seconds: float, carrier_hz: float = CARRIER_HZ):
    """스피커로 캐리어를 틀면서 동시에 마이크로 녹음한다(sd.playrec 로 같은 클록 사용).

    ⚠️ 이 셀프는 진짜 사람이 노트북 앞에 앉아 숨을 쉬어야 의미가 있다 — AI 가 대신 할
    수 없는 부분이다. 조용한 방에서 노트북 스피커/마이크와 30~50cm 거리를 두고
    평소대로 숨쉬면서 돌려야 한다.
    """
    n = int(seconds * FS)
    t = np.arange(n) / FS
    tone = 0.95 * np.sin(2 * np.pi * carrier_hz * t).astype(np.float32)

    print(f"{seconds}초간 {carrier_hz:.0f}Hz 톤을 재생하며 동시에 녹음합니다.")
    print("노트북에서 30~50cm 떨어져 평소대로 숨을 쉬어 주세요 (말하거나 움직이지 말 것).")
    raw = _playrec_raw(tone)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    npy_path = OUT_DIR / "last_recording.npy"
    np.save(npy_path, raw)
    print(f"원본 녹음 저장: {npy_path}")

    _analyze_and_report(raw, "실제 녹음", carrier_hz)


def cmd_sweep(seconds: float, f_lo: float, f_hi: float):
    """스피커+마이크 조합의 **실제 주파수 응답**을 잰다.

    18kHz 고정 캐리어가 너무 약하게 들어왔을 때(에코제거 문제가 아니라면) 다음 질문은
    "이 하드웨어가 대체 어디까지 재생/수신 가능한가"다. f_lo→f_hi 로그 처프를 틀고
    동시에 녹음해, 녹음된 에너지가 주파수별로 어떻게 떨어지는지 그려서 **실제 롤오프
    지점**을 찾는다 — 추측 대신 실측으로 다음 캐리어 주파수를 고른다.
    """
    import sounddevice as sd

    n = int(seconds * FS)
    t = np.arange(n) / FS
    chirp = 0.8 * signal.chirp(t, f0=f_lo, f1=f_hi, t1=seconds, method="logarithmic")
    chirp = chirp.astype(np.float32)

    print(f"{f_lo:.0f}Hz → {f_hi:.0f}Hz 로그 처프를 {seconds}초간 재생+녹음합니다. 조용히 기다려 주세요.")
    raw = _playrec_raw(chirp)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    np.save(OUT_DIR / "sweep_recording.npy", raw)

    import matplotlib
    import matplotlib.pyplot as plt
    import platform
    if platform.system() == "Windows":
        plt.rcParams["font.family"] = "Malgun Gothic"
    plt.rcParams["axes.unicode_minus"] = False

    freqs, psd = signal.welch(raw, fs=FS, nperseg=4096)
    band = (freqs >= f_lo * 0.5) & (freqs <= min(f_hi * 1.2, FS / 2))

    fig, ax = plt.subplots(figsize=(10, 5), dpi=140)
    ax.semilogy(freqs[band], psd[band])
    for ref_f in (8000, 10000, 12000, 14000, 16000, 18000, 20000):
        if freqs[band].min() <= ref_f <= freqs[band].max():
            ax.axvline(ref_f, color="gray", lw=0.6, ls="--")
    ax.set_xlabel("주파수 (Hz)")
    ax.set_ylabel("수신 파워 (log)")
    ax.set_title("스피커+마이크 주파수 응답 실측 (처프 재생/녹음) — 떨어지기 시작하는 지점이 실질적 상한")
    fig.tight_layout()
    out_png = OUT_DIR / "freq_response.png"
    fig.savefig(out_png)
    print(f"저장: {out_png}")

    # 대략적인 -20dB 지점(최대 파워 대비 1/100)을 "실질 상한"으로 보고한다.
    peak = psd[band].max()
    usable = freqs[band][psd[band] > peak / 100]
    if len(usable):
        print(f"참고용 실질 상한(피크 대비 -20dB 유지 구간): 최대 {usable.max():.0f}Hz")


def cmd_analyze(path: str, carrier_hz: float = CARRIER_HZ):
    raw = np.load(path)
    _analyze_and_report(raw, f"저장된 녹음 재분석 ({path})", carrier_hz)


def _analyze_and_report(raw: np.ndarray, title: str, carrier_hz: float = CARRIER_HZ):
    # 🐛 녹음 **전체 평균**으로 캐리어 진폭을 쟀더니, Windows 마이크의 에코제거(AEC)가
    # 처음 1~2초만 통과시키고 나머지를 지워버린 녹음에서도 "정상"으로 잘못 판정됐다
    # (짧은 강한 구간이 긴 평균을 끌어올림). 그래서 **1초 단위 구간별**로 쪼개 찍는다 —
    # AEC가 적응해서 캐리어를 지우기 시작하는 지점이 바로 드러난다.
    n = np.arange(len(raw))
    ref = np.exp(-1j * 2 * np.pi * carrier_hz * n / FS)
    mixed_amp = np.abs(raw * ref * 2)
    sec = FS  # 1초 단위
    n_windows = len(raw) // sec
    window_amps = [mixed_amp[i * sec:(i + 1) * sec].mean() for i in range(n_windows)]
    print("1초 구간별 캐리어 진폭 (처음 8개 / 마지막 8개):")
    print("  처음:", [f"{a:.3f}" for a in window_amps[:8]])
    print("  마지막:", [f"{a:.3f}" for a in window_amps[-8:]])
    early = np.mean(window_amps[:2]) if len(window_amps) >= 2 else 0
    late = np.mean(window_amps[-5:]) if len(window_amps) >= 5 else 0
    if early > 0.01 and late < early * 0.3:
        print(f"⚠️ 초반({early:.3f}) 대비 후반({late:.3f})이 30% 미만으로 꺼짐 — "
              f"Windows 마이크 에코제거(AEC)가 자기 스피커 소리를 지우고 있을 가능성이 높습니다. "
              f"설정 → 사운드 → 마이크 속성 → '향상' 탭에서 에코제거/노이즈 억제를 끄고 다시 녹음해 보세요.")
    elif late > 0.01:
        print(f"✓ 후반부에도 캐리어가 살아 있음({late:.3f}) — 녹음 전 구간이 분석에 유효합니다.")
    else:
        print(f"⚠️ 캐리어가 처음부터 약함({early:.3f}) — 스피커/마이크가 {carrier_hz:.0f}Hz 를 "
              f"잘 못 다룰 수 있습니다. sweep 명령으로 실제 주파수 응답을 먼저 재보세요.")

    baseband = quadrature_demod(raw, FS, carrier_hz)
    breath = extract_breath_phase(baseband, FS)
    plot_result(raw, breath, FS, title, OUT_DIR / "latest_analysis.png", carrier_hz=carrier_hz)


def main():
    p = argparse.ArgumentParser(description="초음파 도플러 호흡 감지 프로토타입")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("selftest", help="합성 신호로 복조 알고리즘만 검증(하드웨어 불필요)")
    rec_p = sub.add_parser("record", help="실제 스피커+마이크로 녹음 후 분석")
    rec_p.add_argument("--seconds", type=float, default=20.0)
    rec_p.add_argument("--freq", type=float, default=CARRIER_HZ, help="캐리어 주파수(Hz)")
    sweep_p = sub.add_parser("sweep", help="처프로 스피커+마이크 주파수 응답 실측")
    sweep_p.add_argument("--seconds", type=float, default=8.0)
    sweep_p.add_argument("--f-lo", type=float, default=5000.0)
    sweep_p.add_argument("--f-hi", type=float, default=22000.0)
    an_p = sub.add_parser("analyze", help="저장된 .npy 녹음을 다시 분석")
    an_p.add_argument("path")
    an_p.add_argument("--freq", type=float, default=CARRIER_HZ, help="캐리어 주파수(Hz)")
    args = p.parse_args()

    if args.cmd == "selftest":
        ok = cmd_selftest()
        raise SystemExit(0 if ok else 1)
    elif args.cmd == "record":
        cmd_record(args.seconds, args.freq)
    elif args.cmd == "sweep":
        cmd_sweep(args.seconds, args.f_lo, args.f_hi)
    elif args.cmd == "analyze":
        cmd_analyze(args.path, args.freq)


if __name__ == "__main__":
    main()

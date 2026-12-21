"""모델 구조 — Multi-Scale CNN(에포크 인코더) + Bi-GRU(컨텍스트) + CRF(전이).

```
X (CONTEXT, 1500, 4) ─ TimeDistributed(Multi-Scale CNN) ─┐
                         커널 51/101/201, stride 20        ├─ concat ─ Bi-GRU[128,64] ─┬─ 4-class logits ─ CRF
S (CONTEXT, 19)      ─ TimeDistributed(Dense 32) ─────────┘                           └─ 심박 BPM 회귀(보조, 기본 꺼짐)
```

설계 근거(모두 `ml/pdf` 논문 실측):
* **첫 conv 커널을 1초 이상으로**: `수면 단계 분류 자동화` p.95 — 커널 7→100 에서 N1 F1
  0.361→0.445, REM 0.663→0.733. 이미지용 작은 커널은 생체신호에 부적합하다.
* **컨텍스트 모델이 비용 대비 효과 1위**: 같은 논문 p.133·134 CNN only → +Bi-RNN +3.55%p,
  `시계열 신경망…EEG` p.40 K=1→20 에서 +5.72%p (REM recall 은 +15.6%p).
* **GRU 선택**: 같은 논문 p.52 — GRU 는 게이트가 2개라 LSTM 보다 파라미터가 적고 학습이
  빠르며 과적합이 덜하다. 학습 예산 1~2시간 제약에 부합한다.
* **멀티스케일은 기대치를 낮춰 잡는다**: `수면 단계 분류 자동화` p.92 가 big/small 2-branch 를
  분리 학습해 비교한 결과 *"크기에 따라 클래스 성능차이가 있다고 볼 수 없다"* 고 반증했다.
  그래서 `build_sleep_model(multiscale=False)` 로 단일 커널과 A/B 할 수 있게 해 둔다.
* **심박 보조 헤드는 기본으로 꺼 둔다**(`--hr-weight 0`): 심박이 이제 **입력**(스칼라 12~13번)
  이라 그걸 출력으로 다시 예측하면 순환이다 — 입력을 베껴 쓰면 손실이 0 이 된다. 헤드 자체는
  남겨 두어 과거 ablation 을 재현할 수 있게 한다.
* **CRF 는 논문 5편 모두 비어 있는 영역**이다(전수 grep 0건). 전이 제약을 학습 가능한
  파라미터로 올리는 것이 이 설계의 차별점이다.
"""
import numpy as np
import tensorflow as tf

from preprocess import (
    BREATH_QUALITY_IDX,
    N_BREATH,
    N_CLASSES,
    N_PSG_SCALARS,
    N_SCALARS,
    RAW_CHANNELS,
    WINDOW,
)

# 멀티스케일 커널 — 50Hz 에서 각각 약 1초 / 2초 / 4초.
MULTISCALE_KERNELS = (51, 101, 201)
FIRST_STRIDE = 20  # 1500 → 75 로 즉시 축소. 학습 시간 예산의 핵심.
D_MODEL = 128
# 잠재공간 정렬 전용 투영 차원. 인코더 출력(d_model)과 같게 두되 **별도 레이어**로
# 둔다 — 정렬 압력이 Bi-GRU 가 받는 특징을 직접 일그러뜨리지 않게 분리하기 위해서다.
ALIGN_DIM = 128
GRU_UNITS = (128, 64)
SCALAR_EMBED = 32
# 호흡 6열의 투영 차원. 스칼라(32)보다 작게 둔다 — 열이 6개뿐이고, 공유 투영이라
# 과하게 크면 PSG 분기에서 과적합한 표현이 그대로 폰 조건으로 넘어온다.
BREATH_EMBED = 16
DROPOUT = 0.1


# 호흡 품질 열만 뽑는 **고정(학습하지 않는) 선택 레이어**.
#
# ⚠️ 왜 Lambda 가 아닌가: `Lambda(lambda t: t[..., i:i+1])` 로 쓰면 `.keras` 로 저장한
# 모델을 **다시 읽을 수 없다** — Keras 3 가 파이썬 람다 역직렬화를 임의 코드 실행
# 위험으로 거부한다(safe_mode). 그러면 `convert.py` 와 `postprocess.py` 가
# `infer_model.keras` 를 읽는 경로가 통째로 깨진다(실측으로 걸렸다).
# 학습하지 않는 Dense 의 커널을 원-핫으로 고정하면 **표준 레이어만** 쓰면서
# 같은 선택을 표현하므로 custom_objects 없이 어디서든 그대로 읽힌다.
def make_quality_gate(context_len, name="breath_gate"):
    layer = tf.keras.layers.Dense(1, use_bias=False, trainable=False, name=name)
    layer.build((None, context_len, N_BREATH))
    onehot = np.zeros((N_BREATH, 1), dtype="float32")
    onehot[BREATH_QUALITY_IDX, 0] = 1.0
    layer.set_weights([onehot])
    return layer


# 선형체인 CRF 의 전이행렬을 학습 가능한 파라미터로 들고 있는 레이어.
class TransitionCRF(tf.keras.layers.Layer):
    """call() 은 logits 를 그대로 통과시킨다 — Keras 의 call 은 텐서 하나를 받아 하나를
    내는 용도라 라벨이 함께 필요한 시퀀스 손실/디코딩에 맞지 않는다. 실제 CRF 계산은
    neg_log_likelihood() / viterbi_decode() 를 명시적으로 호출한다.

    로그 확률로 저장한다 — forward/Viterbi 모두 로그공간에서 돌고, 학습 중 음수 값도 자연스럽다.
    """

    # 전이행렬을 **로그 공간 변수**로 들고 있는다. 확률 공간에서 학습시키면 경사하강이
    # 음수나 1 초과로 밀어내 재정규화가 필요해지는데, 로그로 두면 softmax 한 번으로 끝난다.
    # init_transition_matrix 를 주면 그 값(학습셋 실측 전이빈도)에서 출발한다.
    def __init__(self, n_classes=N_CLASSES, init_transition_matrix=None, **kwargs):
        super().__init__(**kwargs)
        # 전이행렬은 (K,K). init 이 없으면 균등분포로 시작한다 —
        # 학습 데이터에서 추정한 prior 를 넣어 주는 쪽이 수렴이 빠르다.
        self.n_classes = n_classes
        if init_transition_matrix is not None:
            self._init_matrix = np.asarray(init_transition_matrix, dtype=np.float32)
        else:
            self._init_matrix = np.full((n_classes, n_classes), 1.0 / n_classes, dtype=np.float32)

    # 전이행렬을 로그공간 학습 가능 가중치로 만든다.
    def build(self, input_shape):
        # 확률을 **로그공간**에 두고 학습한다. 곱셈이 덧셈이 되어 언더플로가 없고,
        # 제약 없는 실수로 두면 되므로 정규화 제약을 따로 걸 필요가 없다.
        # 1e-6 클립은 log(0) = -inf 를 막는다.
        init_log = np.log(np.clip(self._init_matrix, 1e-6, 1.0)).astype("float32")
        self.log_transitions = self.add_weight(
            name="log_transitions", shape=(self.n_classes, self.n_classes),
            initializer=tf.keras.initializers.Constant(init_log), trainable=True,
        )
        super().build(input_shape)

    # 통과 전용(그래프에 레이어를 연결해 log_transitions 가 학습 변수 목록에 들어가게 한다).
    def call(self, logits):
        # CRF 는 손실·디코딩에서만 쓰이고 forward 에서는 아무것도 하지 않는다.
        # 그래도 그래프에 연결해 둬야 log_transitions 가 모델의 학습 변수로 잡힌다.
        return logits

    # 정답 시퀀스의 음의 로그가능도 (B,). per-epoch 스케일로 나눠 분류 손실과 크기를 맞춘다.
    def neg_log_likelihood(self, logits, labels, normalize=True):
        nll = crf_neg_log_likelihood(logits, labels, self.log_transitions)
        if normalize:
            # ⚠️ 이전 설계는 시퀀스 합을 그대로 더해 CRF 가 분류 손실을 10~20배 압도했다
            # (실측 loss 15~25 vs CE 이론 상한 1.39). 클래스 가중치가 사실상 무력화됐다.
            nll = nll / tf.cast(tf.shape(logits)[1], tf.float32)
        return nll

    # 학습된 전이행렬로 가장 그럴듯한 라벨 시퀀스를 디코딩한다.
    def viterbi_decode(self, logits):
        # 학습으로 갱신된 전이행렬을 그대로 디코딩에 쓴다 —
        # 모델 선택 지표(val_macro_f1)와 보고 지표가 같은 디코더를 쓰게 하기 위함이다.
        return crf_viterbi_decode(logits, self.log_transitions)

    # Keras 직렬화용 — `.keras` 로 저장한 모델을 다시 읽을 때 이 설정으로 레이어를 재구성한다.
    # init_transition_matrix 까지 넣어야 하는 이유: 이 값이 빠지면 로드 시 기본값으로
    # 재초기화돼 **학습된 전이행렬이 조용히 사라진다**.
    def get_config(self):
        config = super().get_config()
        # 전이행렬 초기값까지 직렬화해야 load_model 로 복원했을 때 같은 레이어가 된다.
        config.update({"n_classes": self.n_classes,
                       "init_transition_matrix": self._init_matrix.tolist()})
        return config


# 선형체인 CRF 의 음의 로그가능도. logits (B,T,K), labels (B,T) → (B,)
def crf_neg_log_likelihood(logits, labels, log_transitions):
    """초기 분포는 균등으로 가정한다(postprocess 의 Viterbi 와 같은 전제).
    가변 길이 마스킹은 지원하지 않는다 — 학습 경로는 고정 길이 윈도를 쓴다."""
    logits = tf.cast(logits, tf.float32)
    labels = tf.cast(labels, tf.int32)
    t_len = logits.shape[1]
    n_classes = logits.shape[2]

    # 정답 경로의 점수 = 각 시점의 방출(emission) 로짓 합 + 인접 라벨쌍의 전이 점수 합.
    one_hot = tf.one_hot(labels, n_classes)
    emission_score = tf.reduce_sum(logits * one_hot, axis=[1, 2])

    # (이전,다음) 라벨쌍을 1차원 인덱스로 납작하게 만들어 전이행렬에서 한 번에 뽑는다.
    pairs = labels[:, :-1] * n_classes + labels[:, 1:]
    pair_scores = tf.gather(tf.reshape(log_transitions, [-1]), pairs)
    gold_score = emission_score + tf.reduce_sum(pair_scores, axis=1)

    # forward 알고리즘으로 분배함수 Z 를 구한다. alpha[k] = 시점 t 에 상태 k 로 끝나는
    # 모든 경로의 로그합. logsumexp 로 누적해 수치적으로 안정하게 계산한다.
    alpha = logits[:, 0, :]
    for t in range(1, t_len):
        broadcast = alpha[:, :, None] + log_transitions[None, :, :]
        alpha = logits[:, t, :] + tf.reduce_logsumexp(broadcast, axis=1)
    # NLL = log Z - (정답 경로 점수). 정답이 전체에서 차지하는 비중의 음의 로그다.
    log_z = tf.reduce_logsumexp(alpha, axis=-1)
    return log_z - gold_score


# 로그공간 Viterbi 디코딩. logits (B,T,K) → (B,T) int32
def crf_viterbi_decode(logits, log_transitions):
    logits = tf.cast(logits, tf.float32)
    t_len = logits.shape[1]

    # Viterbi: alpha 의 logsumexp 를 max 로 바꾼 것. delta[k] = 상태 k 로 끝나는
    # **최적** 경로의 점수, psi 는 그 경로의 직전 상태(역추적용).
    delta = logits[:, 0, :]
    psi = []
    for t in range(1, t_len):
        broadcast = delta[:, :, None] + log_transitions[None, :, :]
        psi.append(tf.argmax(broadcast, axis=1))
        delta = logits[:, t, :] + tf.reduce_max(broadcast, axis=1)

    # 마지막 시점에서 가장 점수 높은 상태부터 psi 를 따라 거꾸로 짚어 간다.
    last = tf.argmax(delta, axis=-1)
    path = [last]
    for t in range(t_len - 2, -1, -1):
        last = tf.gather(psi[t], last, batch_dims=1)
        path.append(last)
    path.reverse()
    return tf.cast(tf.stack(path, axis=1), tf.int32)


# 에포크 1개(1500,4)를 d_model 벡터로 만드는 Multi-Scale CNN 인코더.
def build_epoch_encoder(window=WINDOW, channels=RAW_CHANNELS, d_model=D_MODEL,
                        multiscale=True, name="epoch_encoder"):
    """커널 크기가 다른 병렬 브랜치로 서로 다른 시간 스케일을 본다. stride 20 이 첫 레이어에서
    시퀀스를 1500→75 로 줄여 전체 학습 비용을 지배한다."""
    # 커널 크기가 다른 병렬 브랜치로 서로 다른 시간 스케일을 본다
    # (짧은 체동 ~ 긴 자세 변화). single_scale 은 ablation 용이다.
    kernels = MULTISCALE_KERNELS if multiscale else (MULTISCALE_KERNELS[1],)
    inp = tf.keras.layers.Input(shape=(window, channels), name="epoch_input")

    branches = []
    for k in kernels:
        # ⚠️ 첫 레이어의 stride 20 이 시퀀스를 1500 -> 75 로 줄인다.
        # 전체 학습 비용을 지배하는 지점이라 여기를 건드리면 시간 예산이 통째로 바뀐다.
        x = tf.keras.layers.Conv1D(48, k, strides=FIRST_STRIDE, padding="same",
                                   name=f"conv_k{k}_1")(inp)
        x = tf.keras.layers.BatchNormalization(name=f"bn_k{k}_1")(x)
        x = tf.keras.layers.Activation("relu", name=f"relu_k{k}_1")(x)
        x = tf.keras.layers.MaxPooling1D(2, name=f"pool_k{k}")(x)

        residual = tf.keras.layers.Conv1D(96, 1, padding="same", name=f"res_k{k}")(x)
        x = tf.keras.layers.Conv1D(96, 5, padding="same", name=f"conv_k{k}_2")(x)
        x = tf.keras.layers.BatchNormalization(name=f"bn_k{k}_2")(x)
        x = tf.keras.layers.Activation("relu", name=f"relu_k{k}_2")(x)
        x = tf.keras.layers.Add(name=f"add_k{k}")([x, residual])

        # 시간축을 평균으로 접어 에포크당 고정 길이 벡터로 만든다.
        branches.append(tf.keras.layers.GlobalAveragePooling1D(name=f"gap_k{k}")(x))

    merged = branches[0] if len(branches) == 1 else tf.keras.layers.Concatenate(
        name="scale_concat")(branches)
    # 여러 스케일의 출력을 합쳐 d_model 차원 임베딩 하나로 투영한다.
    out = tf.keras.layers.Dense(d_model, activation="relu", name="epoch_embed")(merged)
    return tf.keras.Model(inp, out, name=name)


# 전체 모델을 조립한다. 학습용(2출력)과 추론용(분류 출력만)을 같은 가중치로 함께 반환한다.
def build_sleep_model(context_len=20, multiscale=True, init_transition_matrix=None,
                      d_model=D_MODEL, gru_units=GRU_UNITS, dropout=DROPOUT, unroll=False):
    """반환 dict:
      train_model — {"stage": (B,T,4) logits, "hr": (B,T,1)} 2출력. 학습은 이걸로 fit 한다.
      infer_model — stage 출력만. convert.py/TFLite 가 쓰는 배포 모델.
      crf         — TransitionCRF 레이어(손실·디코딩에서 재사용)
      encoder     — 에포크 인코더 서브모델(WISDM 사전학습 가중치 주입 지점)
    두 모델은 **같은 레이어 객체**를 공유하므로 train_model 을 학습하면 infer_model 도 갱신된다.

    unroll: RNN 을 시간축으로 펼친다. **TFLite 내보내기 전용**이다 — 펼치지 않은 그래프는
    WHILE 루프 안에서 리소스 변수를 읽는데 TFLite 런타임이 그걸 못 찾아
    `READ_VARIABLE failed ... variable != nullptr` 로 추론이 실패한다. 파라미터는 동일하므로
    학습은 unroll=False 로 하고 convert.py 가 unroll=True 로 다시 조립해 가중치만 옮긴다.
    """
    raw_in = tf.keras.layers.Input(shape=(context_len, WINDOW, RAW_CHANNELS), name="raw_input")
    scalar_in = tf.keras.layers.Input(shape=(context_len, N_SCALARS), name="scalar_input")
    # 호흡 6열. 초음파가 꺼진 밤은 전부 0(품질 0)으로 들어와 게이트가 지운다.
    breath_in = tf.keras.layers.Input(shape=(context_len, N_BREATH), name="breath_input")

    encoder = build_epoch_encoder(multiscale=multiscale, d_model=d_model)
    epoch_emb = tf.keras.layers.TimeDistributed(encoder, name="td_encoder")(raw_in)

    scalar_emb = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(SCALAR_EMBED, activation="relu"), name="td_scalar"
    )(scalar_in)
    # ⚠️ 레이어 이름 `td_breath` 는 cotrain 쪽 공유 투영과 **같아야** 한다 —
    # 사전학습 가중치를 이름으로 옮겨 받는 지점이다.
    breath_gate = make_quality_gate(context_len, "breath_gate")(breath_in)
    breath_emb = tf.keras.layers.Multiply(name="breath_gated")([
        tf.keras.layers.TimeDistributed(
            tf.keras.layers.Dense(BREATH_EMBED, activation="relu"), name="td_breath"
        )(breath_in),
        breath_gate])

    x = tf.keras.layers.Concatenate(name="feature_concat")(
        [epoch_emb, scalar_emb, breath_emb])
    for i, units in enumerate(gru_units):
        # ⚠️ GRU 의 `dropout=` 인자를 쓰면 안 된다 — Keras 3 는 RNN 루프 **안에** int64 시드
        # 변수를 만들고, TFLite 변환이 거기서 깨진다("AssignVariableOp was passed int64 ...
        # incompatible with expected resource"). 루프 바깥의 Dropout 레이어로 대체한다.
        x = tf.keras.layers.Bidirectional(
            tf.keras.layers.GRU(units, return_sequences=True, unroll=unroll),
            name=f"bigru_{i}",
        )(x)
        if dropout > 0:
            x = tf.keras.layers.Dropout(dropout, name=f"bigru_{i}_dropout")(x)

    stage_logits = tf.keras.layers.Dense(N_CLASSES, activation=None, name="stage_logits")(x)
    stage_out = tf.keras.layers.Activation("linear", dtype="float32", name="stage")(stage_logits)

    crf = TransitionCRF(N_CLASSES, init_transition_matrix, name="transition_crf")
    stage_out = crf(stage_out)

    # 보조 헤드: 가속도에서 심박을 추정한다. 추론 시 버리므로 앱은 심박 센서가 필요 없다 —
    # 입력이 아니라 **타깃**이라 train/serve skew 가 생기지 않는다.
    hr_out = tf.keras.layers.Dense(1, activation=None, dtype="float32", name="hr")(x)

    return {
        "train_model": tf.keras.Model([raw_in, scalar_in, breath_in],
                                      {"stage": stage_out, "hr": hr_out},
                                      name="sleep_train_model"),
        "infer_model": tf.keras.Model([raw_in, scalar_in, breath_in], stage_out,
                                     name="sleep_infer_model"),
        "crf": crf,
        "encoder": encoder,
    }


# ============================================================
# PSG 공동학습 모델 (EEG·EOG·EMG 를 보조로 쓰는 1단계)
# ============================================================
# 모달리티마다 **인코더만 따로** 두고 그 뒤(td_scalar → Bi-GRU → stage_logits → CRF)는
# 전부 공유한다. 공유 블록은 "수면이 흘러가는 구조"를 담는 부분이라 모달리티와 무관하고,
# EEG 급 라벨 품질의 PSG 로 가르치는 편이 가속도만으로 배우는 것보다 낫다는 가정이다.
#
# PPG(심박) 분기는 선택적이다. PPG 데이터셋이 있으면 심박 기반 수면 분류 모델의
# 지식을 증류로 전이한다. 없으면 PSG 교사만으로 증류한다.
#
# 추론 시 PSG/PPG 분기는 버린다 — `infer_model` 의 입출력이 `build_sleep_model` 과 **동일**하므로
# convert.py 와 Kotlin 코드는 바뀌지 않는다. 이것이 이 설계를 고른 이유다.
def build_cotrain_model(context_len=20, multiscale=True, init_transition_matrix=None,
                        d_model=D_MODEL, gru_units=GRU_UNITS, dropout=DROPOUT, unroll=False,
                        psg_scalar_dim=N_PSG_SCALARS, align_dim=ALIGN_DIM,
                        freeze_teacher=False, with_ppg=False):
    """반환 dict:
      accel_model — 가속도(학생) 분기 {"stage","hr"} 2출력. 가속도 배치로 fit 한다.
      psg_model   — PSG(교사) 분기 {"stage"} 1출력. PSG 배치로 fit 한다(심박이 없다).
      ppg_model   — PPG(교사) 분기 {"stage"} 1출력 (with_ppg=True 일 때만).
      infer_model — 가속도 stage 출력만. **build_sleep_model 과 같은 서명**(배포용).
      accel_logits_model / psg_logits_model / ppg_logits_model — CRF 이전의 raw logits 탭.
      crf / encoder / psg_encoder / ppg_encoder — 손실·디코딩·부분 동결에서 재사용.
    세 모델은 공유 레이어 **객체**를 함께 쓰므로 어느 쪽을 학습해도 공유부가 갱신된다.

    freeze_teacher=True 면 PSG 전용 레이어를 동결한 채 조립한다. 2단계 증류의
    **학생 단계**에서 교사가 더 갱신되지 않게 하는 용도이고, 조립 후에도
    `set_teacher_trainable(parts, False)` 로 같은 상태를 만들 수 있다.

    with_ppg=True 면 PPG 교사 분기를 추가 조립한다. PPG 데이터셋이 없으면 False 로 둔다.
    """
    # --- 공유 레이어를 객체로 먼저 만든다. 같은 객체를 두 번 호출하면 가중치가 공유된다. ---
    scalar_td = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(SCALAR_EMBED, activation="relu"), name="td_scalar")
    # PSG 전용 스칼라 투영. 가속도와 폭(15 vs 11)도 의미도 달라 같은 Dense 를 쓸 수 없다.
    psg_scalar_td = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(SCALAR_EMBED, activation="relu"), name="psg_td_scalar")
    # PPG 전용 스칼라 투영. PPG 는 심박 파형이므로 스칼라 폭이 N_SCALARS 와 같지만
    # 의미(심박 원시 파형 기반)가 달라 별도 Dense 를 둔다.
    ppg_scalar_td = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(SCALAR_EMBED, activation="relu"), name="ppg_td_scalar")
    # --- 호흡 투영. **모든 분기가 같은 객체를 쓴다** — 이게 전이의 전부다. ---
    #
    # 스칼라 투영은 분기마다 분리했다(폭 19 vs 11, 의미도 다름). 호흡은 **반대로**
    # 공유해야 한다: PSG 의 호흡벨트(RIP)와 폰의 초음파 도플러는 **같은 물리량**
    # (흉곽 변위)을 재고, 6열이 전부 스케일 불변이라 값의 의미가 같다.
    # 분리하면 PSG 쪽에서 배운 "호흡 불규칙 → REM" 매핑이 가속도 분기로 **전혀
    # 전달되지 않는다**(공유가 Bi-GRU 부터 시작하므로 그 앞단은 각자 배운다).
    # 같은 Dense 를 쓰면 두 분기가 같은 16차원 좌표에 호흡을 올리므로, PSG 라벨로
    # 배운 매핑이 그대로 폰 조건에서 쓰인다.
    breath_td = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(BREATH_EMBED, activation="relu"), name="td_breath")
    concat = tf.keras.layers.Concatenate(name="feature_concat")
    gru_stack = []
    for i, units in enumerate(gru_units):
        gru = tf.keras.layers.Bidirectional(
            tf.keras.layers.GRU(units, return_sequences=True, unroll=unroll),
            name=f"bigru_{i}")
        drop = (tf.keras.layers.Dropout(dropout, name=f"bigru_{i}_dropout")
                if dropout > 0 else None)
        gru_stack.append((gru, drop))
    logits_dense = tf.keras.layers.Dense(N_CLASSES, activation=None, name="stage_logits")
    stage_act = tf.keras.layers.Activation("linear", dtype="float32", name="stage")
    crf = TransitionCRF(N_CLASSES, init_transition_matrix, name="transition_crf")
    hr_dense = tf.keras.layers.Dense(1, activation=None, dtype="float32", name="hr")

    # --- 모달리티별 인코더(가중치 독립) ---
    accel_encoder = build_epoch_encoder(d_model=d_model, multiscale=multiscale,
                                        name="epoch_encoder")
    psg_encoder = build_epoch_encoder(d_model=d_model, multiscale=multiscale,
                                      name="psg_epoch_encoder")
    # PPG 인코더 — 심박 파형 전용. PPG 데이터셋이 있으면 with_ppg=True 로 활성화한다.
    # PPG 는 심박 신호만 있으므로 스칼라 폭이 N_SCALARS 와 같지만(심박 6열 포함),
    # 원시 채널은 심박 파형(1채널)이다. 그러나 현재 모델은 raw_input 이 4채널을
    # 전제하므로, PPG 분기도 같은 인코더 구조를 쓴다. 심박 파형을 4채널로 복제하거나,
    # PPG 전용 인코더를 만든다. 여기서는 PPG 도 PSG 와 같이 별도 인코더를 둔다.
    ppg_encoder = build_epoch_encoder(d_model=d_model, multiscale=multiscale,
                                      name="ppg_epoch_encoder")

    # --- 정렬 전용 투영(분기마다 독립) ---
    #
    # 왜 따로 두는가: 두 인코더는 이미 같은 64차원을 내지만, **같은 차원인 것과
    # 같은 공간에 있는 것은 다르다**. 분류 헤드를 공유해도 두 인코더가 64차원의
    # 서로 다른 영역을 쓰면 공유 Bi-GRU 는 양쪽 어디에도 안 맞는 타협을 배운다
    # (실측 H13: 공동학습이 가속도 성능을 0.4704 → 0.4119 로 깎았다).
    #
    # 그래서 **정렬 손실 전용 공간**을 하나 더 만든다. GRU 가 받는 특징과 분리해야
    # 정렬 압력이 시퀀스 표현을 직접 일그러뜨리지 않는다.
    # ⚠️ 이 레이어는 **infer_model 경로에 들어가지 않는다** — 배포 모델 불변.
    accel_proj = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(align_dim, activation=None), name="accel_proj")
    psg_proj = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(align_dim, activation=None), name="psg_proj")
    # PPG 정렬 투영
    ppg_proj = tf.keras.layers.TimeDistributed(
        tf.keras.layers.Dense(align_dim, activation=None), name="ppg_proj")
    # ⚠️ PSG 쪽 투영은 **학습하지 않는다**. 정렬은 가속도 → PSG 한 방향이라
    # 이 레이어에는 그래디언트가 오지 않는데(교사를 당기면 전이할 구조가 무너진다),
    # 그대로 두면 Keras 가 매 스텝 "gradients do not exist" 경고를 뱉어 진짜 문제와
    # 구분이 안 된다. 고정 랜덤 투영이어도 정보 손실은 없다 — align_dim 이 d_model 과
    # 같은 정방 행렬이라 거의 확실히 가역이고, 클래스 간 기하가 보존된다.
    psg_proj.trainable = False
    ppg_proj.trainable = False

    # 한 분기를 조립한다. 공유 레이어를 그대로 재호출하는 것이 가중치 공유의 전부다.
    def branch(encoder, prefix, td_name, scalar_dim, scalar_proj, align_proj):
        raw_in = tf.keras.layers.Input(
            shape=(context_len, WINDOW, RAW_CHANNELS), name=f"{prefix}raw_input")
        scalar_in = tf.keras.layers.Input(
            shape=(context_len, scalar_dim), name=f"{prefix}scalar_input")
        # 호흡 6열. 폭과 의미가 분기마다 **같다**(위 breath_td 주석 참조).
        breath_in = tf.keras.layers.Input(
            shape=(context_len, N_BREATH), name=f"{prefix}breath_input")
        # 에포크마다 인코더를 적용(TimeDistributed)해 (B,T,d) 로 만든다.
        enc = tf.keras.layers.TimeDistributed(encoder, name=td_name)(raw_in)
        # 정렬 손실이 볼 임베딩. 분류 경로와 **같은 인코더 출력**에서 갈라져 나오므로
        # 여기에 거는 압력이 인코더까지 그대로 전달된다(그게 목적이다).
        embed = tf.keras.layers.Activation("linear", dtype="float32",
                                           name=f"{prefix}embed")(align_proj(enc))
        # 호흡 품질로 곱셈 게이트를 둔다 — 벨트/초음파가 없는 밤은 품질 0 이라 호흡
        # 임베딩이 통째로 0 이 되고, 모델이 "호흡 없음"을 신호로 본다(hr_available 패턴).
        breath_gate = make_quality_gate(context_len, f"{prefix}breath_gate")(breath_in)
        breath_emb = tf.keras.layers.Multiply(name=f"{prefix}breath_gated")(
            [breath_td(breath_in), breath_gate])
        # 스칼라 임베딩과 이어 붙인다. scalar_proj 는 분기마다 다른 객체다(폭이 다르다).
        x = concat([enc, scalar_proj(scalar_in), breath_emb])
        for gru, drop in gru_stack:
            x = gru(x)
            if drop is not None:
                x = drop(x)
        # 공유 레이어를 그대로 재호출하는 것이 가중치 공유의 전부다 —
        # 같은 객체를 두 번 부르면 Keras 가 가중치를 하나만 만든다.
        # 증류는 CRF 이전의 logits 를 쓴다 — CRF 는 통과 레이어라 값은 같지만,
        # 손실이 보는 대상을 명시적으로 분리해 두면 나중에 CRF 가 바뀌어도 안전하다.
        logits = stage_act(logits_dense(x))
        stage = crf(logits)
        return raw_in, scalar_in, breath_in, x, stage, embed, logits

    a_raw, a_scal, a_breath, a_feat, a_stage, a_embed, a_logits = branch(
        accel_encoder, "", "td_encoder", N_SCALARS, scalar_td, accel_proj)
    # ⚠️ PSG 는 스칼라 폭도 의미도 다르므로 **투영 Dense 를 공유하지 않는다**.
    #    공유 폭을 늘리면 폰이 0 을 8개 더 보내고 Kotlin 상수·fixture·.tflite 입력이
    #    전부 다시 바뀐다. 분리하면 배포 계약(scalar_input 18)이 그대로 유지된다.
    #    에포크 인코더는 이미 분리돼 있고 **공유는 Bi-GRU 부터** 시작한다는 설계와 일관된다.
    p_raw, p_scal, p_breath, _, p_stage, p_embed, p_logits = branch(
        psg_encoder, "psg_", "psg_td_encoder", psg_scalar_dim, psg_scalar_td, psg_proj)

    # PPG 분기 — with_ppg=True 일 때만 조립
    ppg_raw, ppg_scal, ppg_breath, _, ppg_stage, ppg_embed, ppg_logits = branch(
        ppg_encoder, "ppg_", "ppg_td_encoder", N_SCALARS, ppg_scalar_td, ppg_proj)

    parts = {
        "accel_model": tf.keras.Model([a_raw, a_scal, a_breath],
                                      {"stage": a_stage, "hr": hr_dense(a_feat)},
                                      name="accel_train_model"),
        "psg_model": tf.keras.Model([p_raw, p_scal, p_breath], {"stage": p_stage},
                                    name="psg_train_model"),
        # ⚠️ 배포 모델. 정렬 투영(accel_proj)은 여기 **들어가지 않는다** —
        #    a_stage 로 가는 경로에 없으므로 .tflite 입출력과 파라미터 수가 불변이다.
        "infer_model": tf.keras.Model([a_raw, a_scal, a_breath], a_stage, name="sleep_infer_model"),
        # 정렬 손실용 — 같은 입력에서 임베딩만 뽑는다. 학습 루프가 배치마다 호출해
        # 클래스별 프로토타입을 만든다. 추론에는 쓰지 않는다.
        "accel_embed_model": tf.keras.Model([a_raw, a_scal, a_breath], a_embed,
                                            name="accel_embed_model"),
        "psg_embed_model": tf.keras.Model([p_raw, p_scal, p_breath], p_embed,
                                          name="psg_embed_model"),
        # 정렬 손실을 쓸 때 fit 할 모델 — stage/hr 에 align 출력을 더한 것이다.
        # ⚠️ 학습 루프에서 `model.outputs[i]` 로 조립하면 안 된다. Keras 는 dict
        #    출력의 키를 **알파벳 순으로 정렬**해서 outputs[0] 이 "hr" 가 된다
        #    (실측으로 stage 손실이 hr 텐서를 받아 터졌다). 텐서가 눈앞에 있는
        #    여기서 만들어 그 실수를 구조적으로 막는다.
        "accel_align_model": tf.keras.Model(
            [a_raw, a_scal, a_breath],
            {"stage": a_stage, "hr": hr_dense(a_feat), "align": a_embed},
            name="accel_train_model_align"),
        "psg_align_model": tf.keras.Model(
            [p_raw, p_scal, p_breath], {"stage": p_stage, "align": p_embed},
            name="psg_train_model_align"),
        "crf": crf,
        "encoder": accel_encoder,
        "psg_encoder": psg_encoder,
        "accel_proj": accel_proj,
        "psg_proj": psg_proj,
        # 증류 손실 전용 탭 — 교사의 soft target 과 학생 logits 를 같은 서명으로 꺼낸다.
        "accel_logits_model": tf.keras.Model([a_raw, a_scal, a_breath], a_logits,
                                             name="accel_logits_model"),
        "psg_logits_model": tf.keras.Model([p_raw, p_scal, p_breath], p_logits,
                                           name="psg_logits_model"),
        # PPG 교사 모델 — with_ppg=True 일 때만 유효
        "ppg_model": tf.keras.Model([ppg_raw, ppg_scal, ppg_breath], {"stage": ppg_stage},
                                    name="ppg_train_model"),
        "ppg_logits_model": tf.keras.Model([ppg_raw, ppg_scal, ppg_breath], ppg_logits,
                                           name="ppg_logits_model"),
        "ppg_embed_model": tf.keras.Model([ppg_raw, ppg_scal, ppg_breath], ppg_embed,
                                          name="ppg_embed_model"),
        # 공유부 — 부분 동결(예: PSG 로 데운 뒤 가속도 분기만 학습)에서 쓴다.
        "shared_layers": [scalar_td] + [g for g, _ in gru_stack] + [logits_dense, crf],
    }
    # 교사 전용(PSG) 레이어 — 증류 단계에서 통째로 동결하는 단위다. 공유 블록
    # (td_scalar·Bi-GRU·stage_logits·CRF)은 학생이 계속 학습해야 하므로 넣지 않는다.
    # ⚠️ `td_breath` 는 여기 넣지 않는다 — **공유 레이어**라 교사 전용이 아니다.
    # 2단계(학생 증류)에서 동결하지 않아도 안전한 이유: 가속도 소스에는 호흡 데이터가
    # 없어 B 가 전부 0 이고, 품질 열도 0 이라 게이트가 출력을 0 으로 만든다 → Multiply
    # 를 거슬러 올라가는 기울기가 0 이므로 td_breath 가중치는 **그대로 보존된다**.
    # (PSG 분기에서 BOAS 호흡벨트로 배운 매핑이 학생 단계에 망가지지 않는다.)
    parts["teacher_layers"] = [psg_encoder, psg_scalar_td, psg_proj]
    # PPG 교사 전용 레이어
    parts["ppg_teacher_layers"] = [ppg_encoder, ppg_scalar_td, ppg_proj]
    if freeze_teacher:
        set_teacher_trainable(parts, False)
    return parts


# 교사(PSG) 분기의 학습 가능 여부를 한 번에 바꾼다. 2단계 증류의 전환점에서 호출한다.
def set_teacher_trainable(parts, trainable):
    """`psg_proj` 는 원래부터 고정 랜덤 투영이라 True 로 되돌리지 않는다."""
    for layer in parts["teacher_layers"]:
        if layer is parts.get("psg_proj"):
            layer.trainable = False
            continue
        layer.trainable = bool(trainable)
    return parts


# 온도 스케일링 KL 증류 손실. teacher_logits / student_logits 모두 (B,T,K).
def distillation_kl_loss(teacher_logits, student_logits, temperature=2.0, sample_weight=None):
    """교사 분포를 soft target 으로 쓰는 표준 KD 손실이다.

    온도로 나눈 뒤 KL(teacher || student) 을 구하고 `T²` 를 곱한다 — 온도가 올라가면
    그래디언트가 `1/T²` 로 줄어들어, 보정하지 않으면 `--distill-weight` 의 의미가
    온도마다 달라진다(Hinton et al. 2015 와 같은 보정).

    교사 쪽은 `stop_gradient` 로 끊는다. 교사를 동결해도 KL 이 공유 블록을 통해
    교사 출력을 간접적으로 끌어당기는 것을 막는다.
    """
    t = tf.cast(temperature, tf.float32)
    teacher = tf.stop_gradient(tf.cast(teacher_logits, tf.float32)) / t
    student = tf.cast(student_logits, tf.float32) / t
    teacher_logp = tf.nn.log_softmax(teacher, axis=-1)
    student_logp = tf.nn.log_softmax(student, axis=-1)
    kl = tf.reduce_sum(tf.exp(teacher_logp) * (teacher_logp - student_logp), axis=-1)
    if sample_weight is not None:
        w = tf.cast(sample_weight, tf.float32)
        return tf.reduce_sum(kl * w) / tf.maximum(tf.reduce_sum(w), 1e-6) * t * t
    return tf.reduce_mean(kl) * t * t


# 분포 단위 KL 증류 손실 — PSG 교사의 클래스별 logits 분포를 학생이 따라오도록 강제한다.
# PSG/가속도 에포크가 1:1 로 짝지어지지 않으므로(피험자가 다름), 샘플 단위 증류 대신
# 클래스별 logits 통계(평균/분산)를 맞춘다.
def distribution_kl_loss(student_logits, teacher_stats, n_classes=N_CLASSES):
    """교사의 클래스별 logits 분포(평균/분산)를 학생 logits 가 따르도록 KL 발산을 계산한다.

    teacher_stats: dict with 'mean' (N_CLASSES,) and 'var' (N_CLASSES,).
        `mean[c]` = 정답이 c 인 교사 에포크에서 c 번째 logit 의 평균(클래스당 스칼라).
    student_logits: (B, T, N_CLASSES) 학생의 raw logits.

    각 클래스 c 에 대해:
        학생 logits 의 c 클래스 분포를 P_student(c) 로,
        교사 logits 의 c 클래스 분포를 P_teacher(c) 로 보고 KL(P_teacher || P_student) 을 계산한다.
    """
    student_logits = tf.cast(student_logits, tf.float32)
    # (B, T, K) -> (B*T, K) 로 평탄화
    flat = tf.reshape(student_logits, (-1, n_classes))

    loss = tf.constant(0.0, tf.float32)
    counted = tf.constant(0.0, tf.float32)

    for c in range(n_classes):
        # 학생의 c 클래스 logits 분포
        student_c = flat[:, c]  # (B*T,)
        student_mean = tf.reduce_mean(student_c)
        # ⚠️ tf.reduce_variance 는 TF2 에 없다(tf.math 아래에만 있다). 예전 코드가
        # 그걸 불러 증류 손실이 호출되는 순간 AttributeError 로 죽었다.
        student_var = tf.math.reduce_variance(student_c) + 1e-9

        # 교사의 c 클래스 logits 분포 (stop_gradient)
        teacher_mean = tf.cast(teacher_stats['mean'][c], tf.float32)
        teacher_var = tf.cast(teacher_stats['var'][c], tf.float32) + 1e-9

        # 두 가우시안 분포 사이의 KL 발산: KL(N1||N2) = log(σ2/σ1) + (σ1² + (μ1-μ2)²)/(2σ2²) - 1/2
        kl_c = tf.math.log(teacher_var / student_var) + \
               (student_var + tf.square(student_mean - teacher_mean)) / (2.0 * teacher_var) - 0.5
        loss += tf.maximum(kl_c, 0.0)  # 음수 값은 0 으로 클립 (수치 안정성)
        counted += 1.0

    return loss / tf.maximum(counted, 1.0)


# 잠재정렬 손실 — 같은 클래스의 교사/학생 임베딩 프로토타입을 맞춘다.
def latent_alignment_loss(student_embed, teacher_embed, student_labels, teacher_labels,
                          n_classes=N_CLASSES):
    """에포크 1:1 짝짓기가 불가능한 조합(피험자가 서로 다르다)을 전제로 **클래스 조건부
    프로토타입**을 맞춘다 — 배치 안 클래스별 평균 임베딩 사이의 평균제곱오차다.
    양쪽 배치에 **모두** 있는 클래스만 센다. 정렬은 학생 → 교사 한 방향이다.
    """
    student_embed = tf.cast(student_embed, tf.float32)
    teacher_embed = tf.stop_gradient(tf.cast(teacher_embed, tf.float32))
    dim = tf.shape(student_embed)[-1]
    s_flat = tf.reshape(student_embed, (-1, dim))
    t_flat = tf.reshape(teacher_embed, (-1, dim))
    s_lab = tf.reshape(tf.cast(student_labels, tf.int32), (-1,))
    t_lab = tf.reshape(tf.cast(teacher_labels, tf.int32), (-1,))

    loss = tf.constant(0.0, tf.float32)
    counted = tf.constant(0.0, tf.float32)
    for c in range(n_classes):
        s_mask = tf.equal(s_lab, c)
        t_mask = tf.equal(t_lab, c)
        both = tf.logical_and(tf.reduce_any(s_mask), tf.reduce_any(t_mask))

        # 이 클래스의 두 분기 프로토타입(클래스별 임베딩 평균) 사이 거리.
        # tf.cond 로 감싸는 이유: 배치에 그 클래스가 **한쪽에만** 있으면
        # boolean_mask 가 빈 텐서를 내고 reduce_mean 이 NaN 이 된다. 양쪽에
        # 다 있을 때(both)만 계산하고 없으면 0 을 더한다.
        # 기본값 인자로 묶는 것은 루프 변수의 늦은 바인딩을 막기 위한 것이다.
        def _proto_gap(s_mask=s_mask, t_mask=t_mask):
            s_proto = tf.reduce_mean(tf.boolean_mask(s_flat, s_mask), axis=0)
            t_proto = tf.reduce_mean(tf.boolean_mask(t_flat, t_mask), axis=0)
            return tf.reduce_mean(tf.square(s_proto - t_proto))

        loss += tf.cond(both, _proto_gap, lambda: tf.constant(0.0, tf.float32))
        counted += tf.cast(both, tf.float32)
    return loss / tf.maximum(counted, 1.0)



# WISDM 자기지도(디노이징 오토인코더)용 모델. 에포크 인코더만 데우고 디코더는 버린다.
def build_denoise_pretrain_model(window=WINDOW, channels=RAW_CHANNELS, multiscale=True):
    """WISDM 자기지도(디노이징 오토인코더). 에포크 인코더만 데우고 디코더는 버린다.

    ⚠️ 디코더 길이는 **입력과 정확히 같아야** 한다. 예전 구현은 reduced=window//40=37 에서
    stride 4 를 두 번 올려 592 로 끝나 입력 1500 과 맞지 않았다(재구성 손실 계산 자체가
    불가능했고, 한 번도 실행된 적이 없어 드러나지 않았다). 지금은 **window//25 에서 ×5 ×5**
    로 올려 정확히 window 가 되게 하고, 마지막에 단언으로 못 박는다.
    """
    encoder = build_epoch_encoder(window=window, channels=channels, multiscale=multiscale)
    inp = tf.keras.layers.Input(shape=(window, channels), name="noisy_input")
    emb = encoder(inp)                                   # (B, d_model) — 전역 풀링된 임베딩
    # 임베딩에서 (reduced, 16) 으로 펼친 뒤 ×5 ×5 로 올려 정확히 window 로 되돌린다.
    reduced = window // 25                               # 1500 → 60. ×5 ×5 = 1500 으로 되돌린다
    x = tf.keras.layers.Dense(reduced * 16, activation="relu", name="dec_dense")(emb)
    x = tf.keras.layers.Reshape((reduced, 16), name="dec_reshape")(x)
    for i, filters in enumerate((32, 16)):
        x = tf.keras.layers.Conv1DTranspose(filters, 5, strides=5, padding="same",
                                            activation="relu", name=f"dec_up{i}")(x)
    out = tf.keras.layers.Conv1D(channels, 5, padding="same", dtype="float32",
                                 name="dec_out")(x)
    model = tf.keras.Model(inp, out, name="denoise_pretrain")
    assert model.output_shape[1] == window, (
        f"디코더 출력 {model.output_shape[1]} != 입력 {window} — 재구성 손실을 계산할 수 없다")
    return {"model": model, "encoder": encoder}


# 라벨 시퀀스에서 경험적 전이행렬을 만든다. 생리학적 prior 를 가상 관측치로 섞는다.
POPULATION_TRANSITION_PRIOR = np.array([
    [0.70, 0.28, 0.01, 0.01],  # Wake  ->
    [0.05, 0.80, 0.08, 0.07],  # Light ->
    [0.01, 0.15, 0.83, 0.01],  # Deep  ->
    [0.05, 0.20, 0.01, 0.74],  # REM   ->
], dtype=np.float64)


# 라벨 시퀀스 목록 → (K,K) 전이확률. prior_weight 는 prior 를 몇 개의 가상 관측치로 셀지.
def compute_transition_matrix(y_sequences, n_classes=N_CLASSES, prior_weight=1000.0):
    # 생리학적 prior 를 **가상 관측치**로 깔고 시작한다 — 데이터에 없는 전이(예: Deep->REM
    # 직행)를 0 으로 두면 Viterbi 가 그 경로를 영원히 못 쓴다. prior_weight 가 그 세기다.
    counts = POPULATION_TRANSITION_PRIOR[:n_classes, :n_classes].copy() * prior_weight
    for y in y_sequences:
        y = np.asarray(y)
        # 인접 라벨쌍을 세어 경험적 전이 횟수를 누적한다.
        for a, b in zip(y[:-1], y[1:]):
            if 0 <= a < n_classes and 0 <= b < n_classes:
                counts[a, b] += 1
    # 행 단위로 정규화해 '이전 단계가 i 일 때 다음이 j 일 확률'로 만든다.
    return counts / counts.sum(axis=1, keepdims=True)

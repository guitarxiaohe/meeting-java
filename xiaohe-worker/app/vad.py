import numpy as np
from typing import Optional
from .config import settings


def calculate_rms(audio_data: bytes, sample_rate: int = 16000, sample_width: int = 2) -> float:
    """
    计算音频数据的 RMS（均方根）值

    Args:
        audio_data: PCM 音频数据
        sample_rate: 采样率
        sample_width: 采样位宽（字节）

    Returns:
        RMS 值
    """
    if len(audio_data) < sample_width:
        return 0.0

    # 将字节数据转换为 numpy 数组
    if sample_width == 2:
        audio_array = np.frombuffer(audio_data, dtype=np.int16)
    elif sample_width == 4:
        audio_array = np.frombuffer(audio_data, dtype=np.int32)
    else:
        audio_array = np.frombuffer(audio_data, dtype=np.int8)

    # 归一化到 [-1, 1] 范围
    max_value = float(2 ** (sample_width * 8 - 1))
    audio_normalized = audio_array.astype(np.float32) / max_value

    # 计算 RMS
    rms = np.sqrt(np.mean(audio_normalized ** 2))
    return float(rms)


def detect_voice(audio_data: bytes, sample_rate: int = 16000, sample_width: int = 2) -> bool:
    """
    检测音频数据中是否包含语音活动

    Args:
        audio_data: PCM 音频数据
        sample_rate: 采样率
        sample_width: 采样位宽（字节）

    Returns:
        是否检测到语音活动
    """
    rms = calculate_rms(audio_data, sample_rate, sample_width)
    return rms > settings.vad_threshold

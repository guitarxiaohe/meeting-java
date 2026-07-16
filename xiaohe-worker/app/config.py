from pydantic_settings import BaseSettings
from typing import Optional


class Settings(BaseSettings):
    """Worker 配置"""

    # Worker 配置
    worker_port: int = 9009
    worker_internal_token: str = "your_worker_token"

    # Java 后端配置
    java_backend_url: str = "http://localhost:8002"

    # VAD 配置
    vad_threshold: float = 0.015
    silence_close_threshold_ms: int = 15000
    audio_chunk_seconds: int = 3

    # Fun-ASR 实时转写配置
    dashscope_api_key: str = "sk-ws-H.REIYXIY.YKdw.MEQCIEvz6DIE1CIzKMTEIVHIfPPtlyycFMXg70yR3aixr3sKAiBrea_m4IJ-F1R_SCIOnqoI0c8_y6ETztbuaTrvwS6aGA"
    fun_asr_model: str = "fun-asr-realtime"
    fun_asr_frame_ms: int = 100
    fun_asr_sample_rate: int = 16000
    fun_asr_ws_url: str = "wss://dashscope.aliyuncs.com/api-ws/v1/inference"
    fun_asr_ca_file: Optional[str] = None

    class Config:
        env_file = ".env"
        env_file_encoding = "utf-8"


settings = Settings()

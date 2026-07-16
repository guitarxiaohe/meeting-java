import logging
import uvicorn
from .config import settings
from .server import app

# 配置日志
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(name)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)


def main():
    """启动 Worker"""
    logger.info(f"启动 Meeting RTC Worker，端口: {settings.worker_port}")
    uvicorn.run(
        "app.main:app",
        host="0.0.0.0",
        port=settings.worker_port,
        reload=False,
        log_level="info"
    )


if __name__ == "__main__":
    main()

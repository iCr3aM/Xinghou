#!/usr/bin/env python3
"""兼容入口：离线回测已迁移至 scripts/backtest_offline.py（纯标准库，无 numpy）。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))


def main() -> int:
    import backtest_offline
    return backtest_offline.main()


if __name__ == "__main__":
    sys.exit(main())

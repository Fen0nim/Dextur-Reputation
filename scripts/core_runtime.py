"""Pinned runtime for isolated Paper QA. Never included in Reputation artifacts."""
import hashlib
import shutil
from pathlib import Path

CORE_SHA = "f298dcd3016a2dc7ce5656787760398bac04d4aff176669e5444f137db17acca"


def install_core(plugins: Path, jar: Path):
    if hashlib.sha256(jar.read_bytes()).hexdigest() != CORE_SHA:
        raise ValueError("Expected DexturCore 1.0.0 from 992da9a")
    shutil.copyfile(jar, plugins / "DexturCore.jar")

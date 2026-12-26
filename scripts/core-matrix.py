"""Separate Paper processes, disposable worlds and retained console logs."""
import argparse
import hashlib
from pathlib import Path
import queue
import shutil
import sqlite3
import subprocess
import tempfile
import threading
import time
from core_runtime import install_core

ROOT = Path(__file__).resolve().parents[1]
MODES = ("old", "absent", "failed", "duplicate", "split", "revoke", "late", "pending")


def verify(path, digest):
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Unexpected SHA-256: {path}")


def run(args, mode):
    print("Starting", mode, flush=True)
    with tempfile.TemporaryDirectory(dir=args.output) as temp:
        root = Path(temp)
        plugins = root / "plugins"
        plugins.mkdir()
        (root / "cache").mkdir()
        shutil.copyfile(args.mojang, root / "cache/mojang_26.2.jar")
        (root / "eula.txt").write_text("eula=true\n")
        (root / "server.properties").write_text(
            "server-ip=127.0.0.1\nserver-port=0\nonline-mode=true\nenable-query=false\nenable-rcon=false\n"
            "generate-structures=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\n")
        if mode != "absent":
            install_core(plugins, args.core)
        jar = args.old if mode == "old" else ROOT / "reputation-paper/build/libs/DexturReputation.jar"
        shutil.copyfile(jar, plugins / "DexturReputation.jar")
        fault = mode in ("duplicate", "split", "revoke", "pending")
        if fault:
            verify(args.probe, "84ef69ab9ace188e02fcf858669cd1afd7b03d3317943c369fcd14a2e5c72cff")
            shutil.copyfile(args.probe, plugins / "CoreProbe.jar")
        lock = None
        config = plugins / "DexturReputation"
        if mode == "failed":
            data = config / "storage/json"
            data.mkdir(parents=True)
            (data / "state.json").write_text("{broken")
        if mode in ("late", "pending"):
            (config / "storage").mkdir(parents=True)
            storage = (ROOT / "reputation-paper/src/main/resources/storage.yml").read_text()
            (config / "storage.yml").write_text(storage.replace("type: JSON", "type: SQLITE"))
            lock = sqlite3.connect(config / "storage/reputation.sqlite")
            lock.execute("BEGIN EXCLUSIVE")
        proc = subprocess.Popen(["java", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1",
                                 "-Xmx1200M", "-jar", str(args.paper.resolve()), "--nogui"],
                                cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, text=True)
        lines = queue.Queue()
        log = args.output / (mode + ".log")

        def collect():
            with log.open("x") as out:
                for line in proc.stdout:
                    out.write(line)
                    out.flush()
                    lines.put(line)
            lines.put(None)

        reader = threading.Thread(target=collect, daemon=True)
        reader.start()
        seen = []

        def expect(message):
            deadline = time.monotonic() + 180
            while not any(message in line for line in seen):
                line = lines.get(timeout=max(0, deadline - time.monotonic()))
                if line is None:
                    raise RuntimeError("Exited before " + message)
                seen.append(line)

        def send(command):
            print(command, file=proc.stdin, flush=True)

        try:
            expect("Done (")
            if mode == "absent":
                expect("UnknownDependencyException")
            else:
                expect("Core ready Version[major=1, minor=0, patch=0]")
                if lock:
                    send("dexturcore")
                    expect("DexturCore services=0 ")
                    if mode == "late":
                        lock.rollback()
                if mode == "failed":
                    expect("Хранилище JSON не запущено")
                    expect("STOPPED:")
                elif mode != "pending":
                    expect("READY: ReputationService")
                if mode != "pending":
                    send("dexturcore")
                    count = 0 if mode in ("old", "failed") else 1
                    expect(f"DexturCore services={count} subscriptions={int(fault)} observerFailures=0")
                if fault:
                    action = "revoke" if mode == "pending" else mode
                    send("corefault " + action)
                    if lock:
                        expect("Reputation disabled.")
                        lock.rollback()
                    expect("STOPPED:")
                    expect("Rejected stale Core " + action)
            send("stop")
            if proc.wait(timeout=120):
                raise RuntimeError("Shutdown failure")
            reader.join()
            text = log.read_text()
            if mode in ("absent", "failed", "pending") and "READY: ReputationService" in text:
                raise AssertionError("Unexpected readiness")
            if mode != "absent" and "Core stopped services=0 subscriptions=0 observerFailures=0" not in text:
                raise AssertionError("Core leak")
            if any(s in text for s in ("Error occurred while", "Could not pass event", "Command exception:", "NoClassDefFoundError")):
                raise AssertionError("Paper failure")
            print("PASS", mode, flush=True)
        finally:
            if lock:
                lock.close()
            if proc.poll() is None:
                proc.kill()
                proc.wait()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--accept-eula", action="store_true", required=True)
    for key in ("paper", "mojang", "core", "probe", "old", "output"):
        parser.add_argument("--" + key, type=Path, required=True)
    parser.add_argument("--modes", nargs="+", choices=MODES, default=MODES)
    args = parser.parse_args()
    verify(args.paper, "ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1")
    verify(args.mojang, "cdacdfb25898de5e4b4b0e5ddcc2722f77067e46605709c2d886c000ebb63ec5")
    verify(args.old, "202ca8001d1d749e0e952fa090a569af0c29fa62e3e44f174929853b8fda92ff")
    args.output.mkdir(parents=True)
    for mode in args.modes:
        run(args, mode)

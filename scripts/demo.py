#!/usr/bin/env python3
"""Demonstração ponta a ponta da FIAP X, só com a biblioteca padrão do Python.

Pré-requisito: a stack rodando (docker compose up -d --build).

    python3 scripts/demo.py              # fluxo completo: 3 vídeos válidos + 1 corrompido
    python3 scripts/demo.py --peak 30    # pico: 30 uploads simultâneos (veja a fila no Grafana)

Variáveis: BASE_URL (padrão http://localhost:9000) e MAILPIT_URL (padrão http://localhost:8025).
"""

import argparse
import json
import os
import subprocess
import sys
import time
import uuid
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

BASE_URL = os.environ.get("BASE_URL", "http://localhost:9000")
MAILPIT_URL = os.environ.get("MAILPIT_URL", "http://localhost:8025")
OUTPUT = Path(__file__).resolve().parent / "output"
FFMPEG_IMAGE = os.environ.get("FFMPEG_IMAGE", "fiapx/processor-service:local")


def request(method, path, body=None, token=None, headers=None, raw=False):
    headers = dict(headers or {})
    if token:
        headers["Authorization"] = "Bearer " + token
    if isinstance(body, dict):
        body = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(BASE_URL + path, data=body, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=600) as response:
            data = response.read()
            return response.status, data if raw else (json.loads(data) if data else None)
    except urllib.error.HTTPError as e:
        detail = e.read().decode(errors="replace")
        return e.code, detail


def multipart(files):
    boundary = uuid.uuid4().hex
    parts = []
    for path in files:
        parts.append(
            (
                f"--{boundary}\r\n"
                f'Content-Disposition: form-data; name="files"; filename="{path.name}"\r\n'
                "Content-Type: video/mp4\r\n\r\n"
            ).encode()
            + path.read_bytes()
            + b"\r\n"
        )
    body = b"".join(parts) + f"--{boundary}--\r\n".encode()
    return body, {"Content-Type": f"multipart/form-data; boundary={boundary}"}


def generate_videos():
    """Gera vídeos de teste com o ffmpeg da própria imagem do processor-service."""
    OUTPUT.mkdir(exist_ok=True)
    videos = []
    for name, seconds, pattern in [("aula-01.mp4", 8, "testsrc"), ("aula-02.mp4", 12, "smptebars"), ("palestra.mp4", 20, "testsrc2")]:
        target = OUTPUT / name
        if not target.exists():
            print(f"  gerando {name} ({seconds}s)...")
            subprocess.run(
                [
                    "docker", "run", "--rm", "--entrypoint", "ffmpeg",
                    "-v", f"{OUTPUT}:/out", FFMPEG_IMAGE,
                    "-loglevel", "error", "-f", "lavfi", "-i", f"{pattern}=duration={seconds}:size=640x360:rate=25",
                    "-pix_fmt", "yuv420p", f"/out/{name}",
                ],
                check=True,
            )
        videos.append(target)
    corrupted = OUTPUT / "corrompido.mp4"
    corrupted.write_bytes(os.urandom(64 * 1024))
    return videos, corrupted


def login(email, password):
    status, body = request("POST", "/api/auth/register", {"name": "Usuário Demo", "email": email, "password": password})
    print(f"  cadastro: HTTP {status}")
    status, body = request("POST", "/api/auth/login", {"email": email, "password": password})
    if status != 200:
        sys.exit(f"login falhou: {status} {body}")
    print(f"  login: HTTP {status} (token JWT de {body['expiresIn']}s)")
    return body["accessToken"]


def wait_until_done(token, ids, timeout=600):
    start = time.time()
    last = None
    while time.time() - start < timeout:
        _, videos = request("GET", "/api/videos", token=token)
        mine = [v for v in videos if v["id"] in ids]
        summary = ", ".join(f"{v['filename']}={v['status']}" for v in mine)
        if summary != last:
            print(f"  [{time.time() - start:5.1f}s] {summary}")
            last = summary
        if all(v["status"] in ("COMPLETED", "FAILED") for v in mine):
            return mine
        time.sleep(2)
    sys.exit("tempo esgotado esperando o processamento")


def full_demo():
    print("1) Gerando vídeos de teste")
    videos, corrupted = generate_videos()

    print("2) Usuário e senha")
    email = f"demo-{int(time.time())}@fiapx.com"
    token = login(email, "senha-super-segura")
    status, _ = request("GET", "/api/videos")
    print(f"  sem token: HTTP {status} (protegido)")

    print("3) Enviando 4 vídeos numa única requisição (3 válidos + 1 corrompido)")
    body, headers = multipart(videos + [corrupted])
    status, accepted = request("POST", "/api/videos", body, token, headers)
    print(f"  HTTP {status}: " + ", ".join(f"{v['filename']}={v['status']}" for v in accepted))

    print("4) Acompanhando o status (processamento em paralelo pelos workers)")
    done = wait_until_done(token, {v["id"] for v in accepted})

    print("5) Baixando os .zip")
    for video in done:
        if video["status"] == "COMPLETED":
            status, data = request("GET", video["downloadUrl"], token=token, raw=True)
            target = OUTPUT / (Path(video["filename"]).stem + "_frames.zip")
            target.write_bytes(data)
            print(f"  {target.name}: {video['frameCount']} frames, {len(data)} bytes")
        else:
            print(f"  {video['filename']}: FALHOU - {video['failureReason']}")

    print("6) E-mails enviados (Mailpit)")
    time.sleep(3)
    with urllib.request.urlopen(f"{MAILPIT_URL}/api/v1/search?query=to:{email}") as response:
        inbox = json.loads(response.read())
    for message in inbox.get("messages", []):
        print(f"  -> {message['Subject']}")
    print(f"\nAbra {BASE_URL} e entre com {email} / senha-super-segura para ver pela interface.")


def peak(count):
    print(f"Pico: {count} uploads simultâneos")
    videos, _ = generate_videos()
    token = login(f"pico-{int(time.time())}@fiapx.com", "senha-super-segura")

    def upload(i):
        body, headers = multipart([videos[i % len(videos)]])
        return request("POST", "/api/videos", body, token, headers)

    started = time.time()
    with ThreadPoolExecutor(max_workers=min(count, 32)) as pool:
        results = list(pool.map(upload, range(count)))
    accepted = [r[1][0]["id"] for r in results if r[0] == 202]
    print(f"  {len(accepted)}/{count} aceitos (HTTP 202) em {time.time() - started:.1f}s; nenhum descartado")
    print("  Acompanhe a fila 'processor.video-uploaded' no Grafana (http://localhost:3000) ou no RabbitMQ (:15672)")
    done = wait_until_done(token, set(accepted), timeout=1800)
    completed = sum(1 for v in done if v["status"] == "COMPLETED")
    print(f"  {completed}/{len(done)} concluídos em {time.time() - started:.1f}s")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--peak", type=int, help="número de uploads simultâneos")
    args = parser.parse_args()
    peak(args.peak) if args.peak else full_demo()

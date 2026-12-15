"""Fetch fixed build inputs on the build machine. No download code ships in ClariFi."""
import hashlib
import json
import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent / "app/build/inspection"
MODEL = "https://huggingface.co/TensorFold/detectra-v1/resolve/d8709d3c39aa69ab862748badce0d4a06e90bf4c/model.onnx"
SDK = "https://github.com/contentauth/c2pa-android/releases/download/0.1.2/c2pa-release.aar"


def fetch(url, output, expected):
    output.parent.mkdir(parents=True, exist_ok=True)
    if output.exists() and hashlib.sha256(output.read_bytes()).hexdigest() == expected:
        return
    with tempfile.TemporaryDirectory(dir=output.parent) as staging:
        temp = pathlib.Path(staging) / output.name
        subprocess.run(["curl", "--proto", "=https", "--proto-redir", "=https",
                        "--fail", "--silent", "--show-error", "--location", "--retry", "3",
                        "--connect-timeout", "20", "--max-time", "180", "--output", str(temp), url], check=True)
        digest = hashlib.sha256(temp.read_bytes()).hexdigest()
        print(output.name, digest, flush=True)
        if digest != expected:
            raise ValueError("Unexpected SHA-256 for " + output.name)
        temp.replace(output)


if __name__ == "__main__":
    release = json.loads(subprocess.check_output(["curl", "-fsSL", "--retry", "3",
        "https://api.github.com/repos/contentauth/c2pa-android/releases/tags/0.1.2"]))
    asset = next(a for a in release["assets"] if a["name"] == "c2pa-release.aar")
    fetch(SDK, ROOT / "c2pa.aar", asset["digest"].split(":")[1])
    fetch(MODEL, ROOT / "assets/detectra.onnx",
          "1414b9aafaa01a644ed706224973f09b53a1388282104409862df9893b1b962b")

"""Targeted tests for deploy/release.sh using stub docker/git (no real Docker).

Run with: python -m unittest discover -s deploy/tests -v
Requires a bash on PATH (Git Bash on Windows, /bin/bash on Linux).
"""

import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
RELEASE_SH = REPO / "deploy" / "release.sh"

VALID_SHA = "b66170c000000000000000000000000000000000"

STUB_DOCKER = r"""#!/usr/bin/env bash
echo "docker $*" >> "${STUB_LOG:?}"
case "$1" in
  compose)
    case "$*" in
      *" config --quiet"*) [ "${STUB_CONFIG_FAIL:-0}" = "1" ] && exit 1 || exit 0 ;;
      *" config --format json"*) printf '%s' "${STUB_SERVICES_JSON:-}" ;;
      *" config --images"*) printf 'cloudbrain-app:%s\n' "${TAG:-latest}" ;;
      *" up"*) [ "${STUB_UP_FAIL:-0}" = "1" ] && exit 1 || exit 0 ;;
      *" build"*) [ "${STUB_BUILD_FAIL:-0}" = "1" ] && exit 1 || exit 0 ;;
      *" ps -q"*) printf '%s\n' "${STUB_CONTAINERS:-}" ;;
      *) exit 0 ;;
    esac ;;
  image)
    case "$*" in
      *RepoDigests*) printf '%s' "${STUB_DIGEST:-}" ;;
      *) printf '%s' "${STUB_REVISION:-}" ;;
    esac ;;
  inspect)
    case "$*" in
      *Config.Image*) printf '%s' "${STUB_IMAGE_NAME:-cloudbrain-app:latest}" ;;
      *) printf '%s' "${STUB_IMAGE_ID:-sha256:deadbeef}" ;;
    esac ;;
  *) exit 0 ;;
esac
"""

STUB_GIT = r"""#!/usr/bin/env bash
echo "git $*" >> "${STUB_LOG:?}"
if [ "${STUB_GIT_FAIL:-0}" = "1" ]; then exit 1; fi
printf '%s\n' "${STUB_GIT_COMMIT:-}"
"""


def find_bash():
    for candidate in (os.environ.get("BASH"), shutil.which("bash"), r"C:\Program Files\Git\bin\bash.exe"):
        if candidate and os.path.isfile(candidate):
            return candidate
    raise RuntimeError("bash not found; set BASH or install Git for Windows")


class ReleaseScriptTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        root = Path(self.tmp.name)
        self.deploy = root / "deploy"
        self.deploy.mkdir(parents=True)
        shutil.copy(str(RELEASE_SH), self.deploy / "release.sh")
        (self.deploy / "docker-compose.yml").write_text("services: {}\n", encoding="utf-8")
        (self.deploy / "docker-compose.override.yml").write_text("services: {}\n", encoding="utf-8")
        (self.deploy / ".env").write_text("TAG=oldtag\n", encoding="utf-8")

        self.bin = root / "bin"
        self.bin.mkdir()
        for name, content in (("docker", STUB_DOCKER), ("git", STUB_GIT)):
            p = self.bin / name
            p.write_text(content, encoding="utf-8")
            p.chmod(0o755)
        python3 = self.bin / "python3"
        python3.write_text('#!/usr/bin/env bash\nexec "$PYTHON_BIN" "$@"\n', encoding="utf-8")
        python3.chmod(0o755)

        self.log = root / "stub.log"
        self.receipt_dir = root / "receipts"

        self.services = {
            "svc-a": {"build": {"context": "."}, "image": "cloudbrain-svc-a:latest"},
            "svc-b": {"build": {"context": "."}, "image": "cloudbrain-svc-b:latest"},
            "db": {"image": "mysql:8"},
        }
        self.build_commit = VALID_SHA
        self.stub_revision = VALID_SHA
        self.stub_config_fail = "0"
        self.stub_build_fail = "0"
        self.stub_up_fail = "0"

    def tearDown(self):
        self.tmp.cleanup()

    def run_release(self, extra_env=None):
        env = os.environ.copy()
        env["PATH"] = str(self.bin) + os.pathsep + env.get("PATH", "")
        env["STUB_LOG"] = str(self.log)
        env["STUB_SERVICES_JSON"] = json.dumps({"services": self.services})
        env["STUB_CONFIG_FAIL"] = self.stub_config_fail
        env["STUB_BUILD_FAIL"] = self.stub_build_fail
        env["STUB_UP_FAIL"] = self.stub_up_fail
        env["STUB_REVISION"] = self.stub_revision
        env["STUB_DIGEST"] = ""
        env["STUB_IMAGE_NAME"] = "cloudbrain-app:latest"
        env["STUB_IMAGE_ID"] = "sha256:deadbeef"
        env["STUB_CONTAINERS"] = "c1 c2"
        env["STUB_GIT_FAIL"] = "1"
        env["BUILD_COMMIT"] = self.build_commit
        env["RECEIPT_DIR"] = str(self.receipt_dir)
        env["PYTHON_BIN"] = sys.executable
        env.update(extra_env or {})
        return subprocess.run(
            [find_bash(), str(self.deploy / "release.sh")],
            cwd=str(self.deploy), env=env, capture_output=True, text=True,
        )

    def log_lines(self):
        return self.log.read_text(encoding="utf-8").splitlines()

    def test_builds_each_service_sequentially_and_preserves_override(self):
        result = self.run_release()
        self.assertEqual(result.returncode, 0, result.stderr)
        lines = "\n".join(self.log_lines())
        self.assertRegex(lines, r"build --pull --build-arg MAVEN_OPTS=.* svc-a")
        self.assertRegex(lines, r"build --pull --build-arg MAVEN_OPTS=.* svc-b")
        # no -f flag: the override auto-loads because compose runs from deploy/
        self.assertFalse(any(" -f " in l for l in self.log_lines()), self.log_lines())
        self.assertTrue(any("--env-file .env" in l for l in self.log_lines()))
        self.assertTrue(any(" up " in l and "--no-build" in l and "--pull never" in l for l in self.log_lines()))

    def test_rejects_invalid_sha(self):
        self.build_commit = "not-a-sha"
        result = self.run_release()
        self.assertEqual(result.returncode, 2, result.stderr)
        self.assertFalse(any(l.startswith("docker") for l in self.log_lines()))

    def test_skip_build_rejects_mismatched_revision(self):
        self.stub_revision = "c" * 40
        result = self.run_release(extra_env={"SKIP_BUILD": "1"})
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(any(" up " in l for l in self.log_lines()))

    def test_skip_build_skips_build_but_starts(self):
        self.stub_revision = self.build_commit
        result = self.run_release(extra_env={"SKIP_BUILD": "1"})
        self.assertEqual(result.returncode, 0, result.stderr)
        lines = self.log_lines()
        self.assertFalse(any(" build " in l for l in lines))
        self.assertTrue(any(" up " in l for l in lines))

    def test_config_failure_prevents_up_and_tag_change(self):
        self.stub_config_fail = "1"
        result = self.run_release()
        self.assertNotEqual(result.returncode, 0)
        lines = self.log_lines()
        self.assertFalse(any(" up " in l for l in lines))
        self.assertFalse(any(" build " in l for l in lines))
        self.assertEqual((self.deploy / ".env").read_text(encoding="utf-8").strip(), "TAG=oldtag")

    def test_build_failure_prevents_up_and_tag_change(self):
        self.stub_build_fail = "1"
        result = self.run_release()
        self.assertNotEqual(result.returncode, 0)
        lines = self.log_lines()
        self.assertFalse(any(" up " in l for l in lines))
        self.assertEqual((self.deploy / ".env").read_text(encoding="utf-8").strip(), "TAG=oldtag")


if __name__ == "__main__":
    unittest.main()

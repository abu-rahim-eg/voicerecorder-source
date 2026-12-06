#!/usr/bin/env python3
import contextlib
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import check_flac_host as runner


class HostRunnerTest(unittest.TestCase):
    def test_pcm_interleaving_and_little_endian(self):
        self.assertEqual(bytes([0, 128, 239, 158]), runner.pcm16(1, 2))

    def test_missing_executable_fails(self):
        with patch.object(runner.shutil, 'which', return_value=None):
            with self.assertRaises(RuntimeError): runner.verify('missing')

    def manifest_refused(self, manifest):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            (root / 'manifest.json').write_text(json.dumps(manifest))
            with patch.object(runner, 'FIXTURES', root), patch.object(runner.shutil, 'which', return_value='/fake'), patch.object(runner, 'run', return_value=b'fake host\n'):
                with self.assertRaises(ValueError): runner.verify('/fake')

    def test_empty_manifest_fails(self):
        self.manifest_refused([])

    def test_path_escape_fails(self):
        self.manifest_refused([dict(file='../escape.flac')])

    def test_unbounded_format_fails(self):
        self.manifest_refused([dict(file='fixture.flac', rate=48000, channels=2, frames=1000001)])

    def test_failed_subprocess_is_not_success(self):
        import subprocess
        with patch.object(runner.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, b'', b'codec failure')):
            with self.assertRaises(RuntimeError): runner.run(['fake'])


if __name__ == '__main__': unittest.main()

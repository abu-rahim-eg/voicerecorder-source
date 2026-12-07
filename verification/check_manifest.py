"""Check every manifest entry and archive hygiene. Run from a clean extracted checkpoint."""
from pathlib import Path
import hashlib
import json
import sys

root = Path(__file__).resolve().parents[1]
# The stage manifest lives beside an extracted tree, not inside the repository, so its path can be given.
manifest_path = Path(sys.argv[1]) if len(sys.argv) > 1 else root / 'SOURCE-SHA256.json'
manifest = json.loads(manifest_path.read_text())
for name, expected in manifest.items():
    relative = Path(name)
    assert not relative.is_absolute() and '..' not in relative.parts, name
    assert relative.name != 'local.properties' and relative.suffix not in ('.jks', '.keystore', '.p12', '.pem'), name
    file = root / relative
    assert file.is_file() and not file.is_symlink(), name
    assert hashlib.sha256(file.read_bytes()).hexdigest() == expected, name
print(f'PASS: {len(manifest)} source entries match SHA256 manifest; signing/local files excluded')

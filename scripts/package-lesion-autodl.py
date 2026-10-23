"""Build the uploadable AutoDL code bundle, never include tokens, models, patients or caches."""
from pathlib import Path
import hashlib
import zipfile

root=Path(__file__).resolve().parents[1]
source=root/'services'/'lesion-imaging'
output=root/'artifacts'/'lesion-deploy'
output.mkdir(parents=True,exist_ok=True)
archive=output/'cloudbrain-lesion-autodl.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in sorted(source.rglob('*')):
        relative=p.relative_to(source)
        if not p.is_file() or any(part in {'data','models','__pycache__','.pytest_cache','.env','.venv'} for part in relative.parts):continue
        if p.suffix not in {'.py','.md','.txt','.sh','.example'}:continue
        # Windows checkouts may use CRLF; shell scripts must remain runnable after unzip on Linux.
        z.writestr('lesion-imaging/'+relative.as_posix(),p.read_text(encoding='utf-8-sig').replace('\r\n','\n'))
digest=hashlib.sha256(archive.read_bytes()).hexdigest()
(output/'SHA256.txt').write_text(digest+'  '+archive.name+'\n',encoding='utf-8')
print(str(archive))
print(digest)

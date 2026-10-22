from pathlib import Path

path = Path('/home/azureuser/cloudbrain-app/services/lesion-imaging/lesion/app.py')
text = path.read_text(encoding='utf-8')
mapping = '            "lidcDerivedDemo": "lidc-derived-audit/lidc-derived-demo-audit.json",\n'
if '"lidcDerivedDemo"' not in text:
    needle = '            "physionet": "physionet/selected-provenance.json",\n'
    if needle not in text:
        raise SystemExit('expected source inventory mapping not found')
    text = text.replace(needle, needle + mapping, 1)
else:
    text = text.replace(
        '            "lidcDerivedDemo": "private-lidc-derived/lidc-derived-demo-audit.json",\n',
        mapping,
        1,
    )
if '"internalTechnicalMetricsEligible"' not in text:
    needle = '                    if name == "physionet":\n'
    block = '''                    if name == "lidcDerivedDemo":
                        source = payload.get("source") or {}
                        scope = payload.get("useScope") or {}
                        totals = payload.get("totals") or {}
                        inventory = {
                            "archiveBytes": source.get("archiveBytes"),
                            "archiveSha256": source.get("archiveSha256"),
                            "format": source.get("format"),
                            "images": totals.get("images"),
                            "labels": totals.get("labels"),
                            "clinicalScorable": scope.get("clinicalScorable"),
                            "clinicalStatus": scope.get("clinicalStatus"),
                            "internalTechnicalMetricsEligible": scope.get("internalTechnicalMetricsEligible"),
                            "patientSplitStatus": scope.get("patientSplitStatus"),
                            "crossSplitPatientOverlap": payload.get("crossSplitPatientOverlap"),
                        }
'''
    if needle not in text:
        raise SystemExit('expected physionet inventory branch not found')
    text = text.replace(needle, block + needle, 1)
path.write_text(text, encoding='utf-8')
print('patched')

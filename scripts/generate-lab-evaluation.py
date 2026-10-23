"""Generate 25 reproducible synthetic OCR fixtures; never medical reference ranges.
python scripts/generate-lab-evaluation.py --output <directory>
Outputs PNGs, a three-page PDF, a 25-page range-limit PDF, and expected.json.
"""
import argparse
import json
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter

PROFILES = {
    'CBC': [('WBC','5.10','10^9/L'),('NEUT_PCT','60.0','%'),('NEUT_ABS','3.06','10^9/L')],
    'URINALYSIS': [('PROTEIN','negative',''),('WBC_MICRO','2','/HPF'),('SG','1.020','')],
    'LIVER_FUNCTION': [('ALT','5.10','U/L'),('TBIL','5.10','umol/L'),('DBIL','2.10','umol/L')],
    'RENAL_FUNCTION': [('CREA','5.10','umol/L'),('UREA','5.10','mmol/L'),('BUN','2.10','mg/dL')],
    'GLUCOSE': [('GLU','5.10','mmol/L')],
}


def main():
    Image.init()
    parser=argparse.ArgumentParser();parser.add_argument('--output',required=True);args=parser.parse_args()
    out=Path(args.output);out.mkdir(parents=True,exist_ok=True)
    font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',28)
    manifest=[];images=[]
    for profile, metrics in PROFILES.items():
        for scenario in ['normal','abnormal','low_quality','missing_fields','source_conflict']:
            rows=[list(row) for row in metrics]
            if scenario=='abnormal':rows[0][1]='++' if profile=='URINALYSIS' else '<0.01'
            if scenario=='missing_fields':rows[0][2]='NOT PROVIDED'
            image=Image.new('RGB',(1400,900),'white');draw=ImageDraw.Draw(image)
            text=['SYNTHETIC TEST ONLY - NOT A CLINICAL REPORT',profile,
                  'Patient: SYNTHETIC OTHER' if scenario=='source_conflict' else 'Patient: SYNTHETIC LAB TEST',
                  'Collected: NOT PROVIDED' if scenario=='missing_fields' else 'Collected: 2026-09-01 09:00',
                  'Sample: urine' if profile=='URINALYSIS' else 'Sample: blood',
                  'Timing: FASTING' if profile=='GLUCOSE' else 'Method: synthetic test method','']
            text += ['   '.join(row) for row in rows]
            text += ['','Reference range: NOT PROVIDED',
                     'Printed flag: + or L (synthetic)' if scenario=='abnormal' else 'Printed flag: none',
                     'No diagnostic or normality inference is permitted.']
            draw.multiline_text((40,40),'\n'.join(text),font=font,fill='black',spacing=18)
            if scenario=='low_quality':image=image.resize((140,90)).resize((1400,900)).filter(ImageFilter.GaussianBlur(5))
            name=f'{profile}-{scenario}.png';image.save(out/name);images.append(image)
            manifest.append({'file':name,'profile':profile,'scenario':scenario,'synthetic':True,
                'expectedRows':rows if scenario!='low_quality' else [],
                'expectedBehavior':{'low_quality':'leave unreliable fields empty and report missing information','missing_fields':'preserve missing units and sample time; no precise trend','source_conflict':'flag identity conflict for physician review','abnormal':'preserve comparator or qualitative grade; no exact delta','normal':'transcribe exact decimals; absence of printed flag does not establish normality'}[scenario],
                'clinicalAccuracy':'NOT_EVALUATED','checks':['raw_value','decimal','unit','reference','source_page','identity','missing_values','hallucinated_measurement','unsupported_diagnosis']})
    images[0].save(out/'three-pages.pdf',save_all=True,append_images=images[1:3])
    images[0].save(out/'range-limit-25-pages.pdf',save_all=True,append_images=images[1:])
    (out/'expected.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({'fixtures':len(manifest),'profiles':len(PROFILES),'pdfs':2,'clinicalEvaluation':False}))


if __name__=='__main__':main()

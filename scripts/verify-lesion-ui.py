"""Browser-only fixture verification. Does not call/write patient APIs or run clinical models."""
import base64
import io
import json
from pathlib import Path
from PIL import Image, ImageDraw
from playwright.sync_api import sync_playwright

root=Path(__file__).resolve().parents[1]
out=root/'artifacts'/'lesion-deploy'
out.mkdir(parents=True,exist_ok=True)
im=Image.new('RGB',(512,512),'#101a24')
draw=ImageDraw.Draw(im)
for x in range(0,512,32):draw.line((x,0,x,512),fill='#1d3344');draw.line((0,x,512,x),fill='#1d3344')
draw.text((20,20),'UI TEST PHANTOM - NOT A PATIENT SCAN',fill='white')
stream=io.BytesIO();im.save(stream,format='PNG');url='data:image/png;base64,'+base64.b64encode(stream.getvalue()).decode()
series={'id':'s1','batch':'b1','shape':[512,512,30],'spacing':[.7,.7,1.25],'affineLps':[],'orientation':[1,0,0,0,1,0],'burnedInFlag':False,'digest':'ui-fixture'}
lesions=[{'lesionId':f'L{i}','box':[120,120,0,165,165,5],'confidence':.3,'origin':'DETECTOR','mask':None,'anatomy':'肺','description':'界面测试候选，仅验证布局与编辑交互，不代表模型结果。','measurement':'','lowConfidence':True} for i in range(1,21)]
state={'enabled':True,'status':'RETRIEVED','version':3,'phase':'病例检索完成，可生成报告','import':{'batchId':'b1','patientIdentifier':'UI-TEST','series':[series]},'seriesId':'s1','pixelsReviewed':True,'patientConfirmed':True,'lesions':lesions,'analysisTaskId':101,'retrievalStatus':'NO_MATCH'}
report={'findings':'\n'.join(f'界面验收长草稿第{i}行，非医学结果。' for i in range(150)),'impression':'界面测试提示','recommendations':'','limitations':'仅用于界面验收','citations':[],'ragStatus':'NO_MATCH'}
task={'id':102,'orderId':999999,'kind':'REPORT','profile':'CHEST_CT','status':'SUCCEEDED','parentId':101,'confirmedVersion':1,'selections':[],'scope':'UI测试','clinicalContext':'','result':report,'confirmedFindings':[],'error':None,'sourceType':'DICOM'}
def route_handler(route):
    path=route.request.url
    if route.request.method=='OPTIONS':data=None
    elif '/detail/999999' in path:data={'orderId':999999,'orderNo':'UI-ONLY','patientId':999999,'patientName':'界面验收样本','itemName':'胸部 CT','examProfileCode':'CHEST_CT','departmentName':'检查科','applyDoctorName':'界面验收','status':'PROCESSING','clinicalDiagnosis':'仅验证页面布局，不是真实患者或模型结果。','purpose':'界面测试'}
    elif '/slices/' in path:data={'dataUrl':url,'index':0,'shape':series['shape']}
    elif path.endswith('/lesions'):data=state
    elif path.endswith('/tasks'):data=[task]
    elif '/notifications' in path:data={'list':[],'unreadCount':0}
    elif '/workbench' in path:data={}
    else:data=[]
    route.fulfill(status=200,content_type='application/json',headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'},body=json.dumps({'code':200,'message':'success','data':data},ensure_ascii=False))

with sync_playwright() as p:
    browser=p.chromium.launch(channel='msedge',headless=True)
    errors=[]
    for name,width,height in [('desktop',1440,1100),('narrow',390,844)]:
        context=browser.new_context(viewport={'width':width,'height':height})
        context.add_init_script("localStorage.setItem('doctorToken','ui-test-only');localStorage.setItem('doctorInfo',JSON.stringify({id:999999,username:'ui-test',name:'界面验收',roleId:'exam'}));")
        context.route('**/api/**',route_handler)
        page=context.new_page();page.on('pageerror',lambda error:errors.append(str(error)))
        page.goto('http://127.0.0.1:5174/orders/999999/result')
        page.get_by_role('button',name='DICOM 肺结节工作区').click()
        page.locator('.lesion-row').first.wait_for()
        page.evaluate('document.fonts.ready')
        page.locator('.ct-viewport svg image').wait_for()
        assert page.locator('.review-scroll').evaluate('(e)=>e.scrollHeight>e.clientHeight')
        original=page.locator('.ct-viewport').bounding_box()
        original_y=page.locator('.ct-viewport').evaluate('(e)=>{let y=0;for(let n=e;n;n=n.offsetParent)y+=n.offsetTop;return y}')
        page.locator('.tab-bar').get_by_role('button',name='报告草稿').click()
        page.locator('.draft-text').wait_for()
        updated=page.locator('.ct-viewport').bounding_box()
        assert abs(original['height']-updated['height'])<1
        page.screenshot(path=str(out/f'lesion-{name}.png'),full_page=True)
        updated_y=page.locator('.ct-viewport').evaluate('(e)=>{let y=0;for(let n=e;n;n=n.offsetParent)y+=n.offsetTop;return y}')
        assert abs(original_y-updated_y)<1,(name,original_y,updated_y)
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth+1'),name+' horizontal overflow'
        page.evaluate('document.querySelectorAll("*").forEach(e=>{if(e.scrollTop)e.scrollTop=0});scrollTo(0,0)')
        page.screenshot(path=str(out/f'lesion-{name}.png'),full_page=True)
        context.close()
    browser.close()
    assert not errors,errors
print(json.dumps({'status':'PASS','viewports':['1440x1100','390x844'],'usesOnlyUiFixtures':True,'actualGpuOrClinicalValidation':False}))

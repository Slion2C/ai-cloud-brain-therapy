import {beforeEach,describe,it,expect,vi} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import LabImportPanel from '@/components/lab/LabImportPanel.vue'
import {newMetric,type LabImport} from '@/types/lab'
const api=vi.hoisted(()=>({imports:vi.fn(),importDetail:vi.fn(),confirmImport:vi.fn(),previewImport:vi.fn(),template:vi.fn()}))
vi.mock('@/api/lab',()=>({labApi:api}))
const batch:LabImport={id:7,orderId:1,filename:'report.csv',status:'PREVIEW',fileHash:'abc',audit:[],parsed:{metadata:{patientId:'2',orderNo:'L1',profile:'CBC',reviewStatus:'REVIEWED'},issues:[],rows:[{row:2,values:{name:'White cells',valueType:'NUMERIC',rawValue:'<0.010',unit:'10^9/L'},suggestedCode:'',issues:[]}]}}
const props={orderId:1,patientId:2,orderNo:'L1',profile:'CBC',version:1,catalog:[{code:'WBC',name:'白细胞',valueType:'NUMERIC',aliases:[]}],existingMetrics:[{...newMetric(),name:'Original',rawValue:'3'}],beforeImport:vi.fn(async()=>4)}
beforeEach(()=>{vi.clearAllMocks();api.imports.mockResolvedValue([structuredClone(batch)]);api.importDetail.mockResolvedValue({...batch,status:'IMPORTED'});api.confirmImport.mockResolvedValue({importId:7,duplicate:false,workspace:{version:5,confirmed:false}})})
describe('Lab import review',()=>{
  it('requires explicit unknown mapping and replacement before importing with latest saved version',async()=>{
    const view=mount(LabImportPanel,{props});await flushPromises()
    const confirm=view.findAll('button').find(b=>b.text()==='确认导入，进入指标核对')!
    expect(confirm.attributes('disabled')).toBeDefined();expect(view.text()).toContain('<0.010')
    await view.get('[aria-label="第2行标准映射"]').setValue('WBC');expect(confirm.attributes('disabled')).toBeDefined()
    await view.get('input[type="checkbox"]').setValue(true);expect(confirm.attributes('disabled')).toBeUndefined()
    await confirm.trigger('click');await flushPromises()
    expect(api.confirmImport).toHaveBeenCalledWith(1,7,4,true,[{row:2,code:'WBC'}]);expect(view.emitted('imported')).toHaveLength(1);expect(view.emitted('settled')).toHaveLength(1);view.unmount()
  })
  it('keeps preview available and releases editing after confirmation fails',async()=>{
    api.confirmImport.mockRejectedValue(new Error('草稿版本已变化'));const view=mount(LabImportPanel,{props});await flushPromises()
    await view.get('[aria-label="第2行标准映射"]').setValue('');await view.get('input[type="checkbox"]').setValue(true)
    await view.findAll('button').find(b=>b.text()==='确认导入，进入指标核对')!.trigger('click');await flushPromises()
    expect(view.text()).toContain('草稿版本已变化');expect(view.emitted('imported')).toBeUndefined();expect(view.emitted('settled')).toHaveLength(1);expect(view.text()).toContain('<0.010');view.unmount()
  })
  it('blocks row errors even with mappings and replacement confirmation',async()=>{
    const invalid=structuredClone(batch);invalid.parsed.issues=[{row:0,field:'patientId',severity:'ERROR',message:'患者不一致'}];api.imports.mockResolvedValue([invalid]);const view=mount(LabImportPanel,{props});await flushPromises()
    await view.get('[aria-label="第2行标准映射"]').setValue('WBC');await view.get('input[type="checkbox"]').setValue(true)
    expect(view.findAll('button').find(b=>b.text()==='确认导入，进入指标核对')!.attributes('disabled')).toBeDefined();expect(api.confirmImport).not.toHaveBeenCalled();view.unmount()
  })
})

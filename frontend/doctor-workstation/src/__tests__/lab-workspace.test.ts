import {describe,it,expect,vi,afterEach} from 'vitest'
import {mount} from '@vue/test-utils'
import LabMetricsEditor from '@/components/lab/LabMetricsEditor.vue'
import LabTaskPanel from '@/components/lab/LabTaskPanel.vue'
import LabReportUploader from '@/components/lab/LabReportUploader.vue'
import {newMetric,flag,type LabTask} from '@/types/lab'

afterEach(()=>vi.useRealTimers())
describe('Lab review and progress',()=>{
  it('accepts dropped reports and blocks another drop while uploading',async()=>{
    const view=mount(LabReportUploader,{props:{hasFiles:false}})
    const file=new File(['report'],'report.pdf',{type:'application/pdf'})
    await view.get('.drop-zone').trigger('dragenter');expect(view.text()).toContain('松开以上传报告')
    await view.get('.drop-zone').trigger('drop',{dataTransfer:{files:[file]}})
    expect(view.emitted('upload')).toEqual([[[file]]])
    await view.setProps({disabled:true,uploading:true})
    await view.get('.drop-zone').trigger('drop',{dataTransfer:{files:[file]}})
    expect(view.emitted('upload')).toHaveLength(1);expect(view.text()).toContain('正在上传报告');view.unmount()
  })
  it('compact metric paging preserves edits and review across items',async()=>{
    const first={...newMetric(),name:'First',rawValue:'1',reviewed:true},second={...newMetric(),name:'Second',rawValue:'2',reviewed:true}
    const view=mount(LabMetricsEditor,{props:{metrics:[first,second],catalog:[],compact:true}})
    await view.get('[aria-label="原始结果"]').setValue('1.2')
    await view.findAll('button').find(x=>x.text()==='下一项 →')!.trigger('click')
    expect((view.get('[aria-label="原始结果"]').element as HTMLInputElement).value).toBe('2')
    expect(second.reviewed).toBe(true)
    await view.findAll('button').find(x=>x.text()==='← 上一项')!.trigger('click')
    expect((view.get('[aria-label="原始结果"]').element as HTMLInputElement).value).toBe('1.2');expect(first.reviewed).toBe(false);view.unmount()
  })
  it('editing a reviewed value clears review without altering its report source',async()=>{
    const m={...newMetric({code:'WBC',name:'白细胞',valueType:'NUMERIC',aliases:[]}),rawValue:'5.1',reviewed:true,origin:'REPORT',refs:['7:2']}
    const view=mount(LabMetricsEditor,{props:{metrics:[m],catalog:[]}})
    await view.get('[aria-label="原始结果"]').setValue('<0.1')
    expect(m.reviewed).toBe(false);expect(m.rawValue).toBe('<0.1');expect(m.refs).toEqual(['7:2'])
    await view.findAll('button').find(x=>x.text()==='报告 7:2')!.trigger('click')
    expect(view.emitted('source')).toEqual([['7:2']]);view.unmount()
  })
  it('never calls a missing, one-sided or qualitative reference normal',()=>{
    const m={...newMetric(),rawValue:'5',unit:'mmol/L',reviewed:true}
    expect(flag(m)).toBe('待判定')
    expect(flag({...m,referenceText:'<6',upper:'6'})).toBe('待判定')
    expect(flag({...m,referenceText:'3-6',lower:'3',upper:'6',rawValue:'>7'})).toBe('待判定')
    expect(flag({...m,referenceText:'3-6',lower:'3',upper:'6'})).toBe('范围内')
  })
  it('shows elapsed progress and preserves explicit cancellation',async()=>{
    vi.useFakeTimers();vi.setSystemTime(new Date('2026-09-21T10:00:05'))
    const task:LabTask={id:1,orderId:1,previousOrderId:null,kind:'ANALYSIS',status:'RUNNING',phase:'识别第1批',version:0,result:null,error:null,createdAt:'2026-09-21T10:00:00',input:{kind:'ANALYSIS',version:0}}
    const view=mount(LabTaskPanel,{props:{task}})
    expect(view.get('[role="status"]').text()).toContain('已等待 5 秒')
    await vi.advanceTimersByTimeAsync(2000);expect(view.text()).toContain('已等待 7 秒')
    await view.findAll('button').find(x=>x.text()==='取消任务')!.trigger('click');expect(view.emitted('cancel')).toHaveLength(1);view.unmount()
  })
  it('long report is paged and cannot apply before confirmation',async()=>{
    const task:LabTask={id:1,orderId:1,previousOrderId:null,kind:'REPORT',status:'SUCCEEDED',phase:'待核对',version:1,result:{summary:'摘要'.repeat(1000),interpretation:'解读',recommendations:'',limitations:'不足',citations:[],citationIds:[],retrievalStatus:'NO_MATCH',evidenceSummary:{gate:'REVIEW_REQUIRED',evidenceMode:'NONE',claimCount:1,supportedClaimCount:0,validSourceCount:0,conflict:false,reasonCodes:['NO_RAG_SOURCE'],traceId:'trace-1'}},error:null,createdAt:'2026-09-21T10:00:00',input:{kind:'REPORT',version:1}}
    const view=mount(LabTaskPanel,{props:{task,canApply:true}})
    expect(view.text()).toContain('需要人工复核')
    expect(view.text()).not.toContain('采用到本次报告')
    await view.findAll('button').find(x=>x.text()==='异常解读')!.trigger('click');expect(view.get('.lab-ai-body').text()).toBe('解读')
    await view.setProps({task:{...task,status:'CONFIRMED'}});expect(view.text()).toContain('采用到本次报告');view.unmount()
  })
})

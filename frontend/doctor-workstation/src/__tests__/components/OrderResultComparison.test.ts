import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { defineComponent } from 'vue'
import OrderResultView from '@/views/OrderResultView.vue'

const state=vi.hoisted(()=>({
  route:{params:{id:'2'},path:'/orders/2/result',query:{} as Record<string,string>},
  push:vi.fn(),replace:vi.fn(),fetch:vi.fn(),complete:vi.fn(),task:vi.fn(),apply:vi.fn(),
}))
vi.mock('vue-router',()=>({useRoute:()=>state.route,useRouter:()=>({push:state.push,replace:state.replace,back:vi.fn()})}))
vi.mock('@/api/client',()=>({getDoctorInfo:()=>({id:7,roleId:'exam'})}))
vi.mock('@/api/examArchive',()=>({archiveApi:{task:state.task,apply:state.apply}}))
vi.mock('@/composables/useDoctorOrder',()=>({useDoctorOrder:()=>({fetchExamDoctorOrderDetail:state.fetch,completeExamOrder:state.complete})}))
vi.mock('element-plus',()=>({ElMessage:{success:vi.fn(),info:vi.fn(),error:vi.fn()}}))
const entry=defineComponent({emits:['open'],template:'<button class="open-comparison" @click="$emit(\'open\',1)">历史对比</button>'})
const ai=defineComponent({emits:['adopted','invalidated'],template:'<div />'})
const key='exam-record-draft:7:2', comparison='【前后检查对比】\n确认后的变化'
const wrappers:ReturnType<typeof mount>[]=[]
function render(){const w=mount(OrderResultView,{global:{stubs:{ArchiveComparisonEntry:entry,ExamAiWorkspace:ai,ExamAttachmentUploader:true,'el-tag':true}}});wrappers.push(w);return w}
function value(w:ReturnType<typeof mount>,id:string){return (w.get(id).element as HTMLTextAreaElement).value}
function saved(){return JSON.parse(sessionStorage.getItem(key)!)}
function seed(){sessionStorage.setItem(key,JSON.stringify({form:{summary:'手工所见',doctorInterpretation:'手工解读',abnormalFlags:'待核对',aiInterpretation:''}}))}
beforeEach(()=>{
  vi.resetAllMocks();sessionStorage.clear();state.route.query={}
  state.fetch.mockResolvedValue({orderId:2,status:'PROCESSING',itemName:'头颅CT',examProfileCode:'HEAD_CT'})
  state.task.mockResolvedValue({id:9,currentOrderId:2,status:'APPLIED',version:2})
  state.apply.mockResolvedValue({taskId:9,version:2,text:comparison})
  state.replace.mockImplementation(async()=>{state.route.query={}})
})
afterEach(()=>{wrappers.splice(0).forEach(w=>w.unmount());sessionStorage.clear()})
describe('recording and comparison navigation',()=>{
  it('saves manual fields before leaving and restores them on return',async()=>{
    const w=render();await flushPromises()
    await w.get('#result-summary').setValue('手工所见');await w.get('#result-interpretation').setValue('手工解读')
    await w.get('.open-comparison').trigger('click')
    expect(saved().form.summary).toBe('手工所见')
    expect(state.push).toHaveBeenCalledWith({path:'/exam-comparison',query:{previous:1,current:'2',from:'record'}})
    w.unmount();const returned=render();await flushPromises()
    expect(value(returned,'#result-interpretation')).toBe('手工解读')
  })
  it('appends once, preserves manual content, and submits the accepted version',async()=>{
    seed();state.route.query={comparisonTask:'9'};const w=render();await flushPromises()
    expect(value(w,'#result-interpretation')).toBe('手工解读\n\n'+comparison)
    w.unmount();state.route.query={comparisonTask:'9'};const returned=render();await flushPromises()
    expect(value(returned,'#result-interpretation').split(comparison)).toHaveLength(2)
    await returned.findAll('button').find(b=>b.text()==='提交完成')!.trigger('click');await flushPromises()
    expect(state.complete).toHaveBeenCalledWith(expect.objectContaining({summary:'手工所见',acceptedComparisonId:9,comparisonVersion:2,aiInterpretation:''}))
    expect(sessionStorage.getItem(key)).toBeNull()
  })
  it('rejects a comparison belonging to another order without changing the report',async()=>{
    seed();state.route.query={comparisonTask:'9'};state.task.mockResolvedValue({id:9,currentOrderId:99,status:'APPLIED',version:2})
    const w=render();await flushPromises();expect(state.apply).not.toHaveBeenCalled()
    expect(value(w,'#result-interpretation')).toBe('手工解读');expect(w.get('[role="alert"]').text()).toContain('不属于')
  })
  it('does not resurrect a removed comparison when the ordinary AI draft is reverted',async()=>{
    seed();state.route.query={comparisonTask:'9'};const w=render();await flushPromises()
    w.findComponent(ai).vm.$emit('adopted',22,{findings:'新所见',impression:'新提示',recommendations:'',limitations:''});await flushPromises()
    await w.findAll('button').find(b=>b.text()==='撤销对比摘要采用')!.trigger('click')
    w.findComponent(ai).vm.$emit('invalidated');await flushPromises()
    expect(value(w,'#result-interpretation')).toBe('手工解读')
    expect(saved().acceptedComparisonId).toBeUndefined()
  })
  it('does not request history comparison for an unmapped imaging project',async()=>{
    state.fetch.mockResolvedValue({orderId:2,status:'PROCESSING',itemName:'腰椎 MRI',examProfileCode:null})
    const w=render();await flushPromises()
    expect(w.findComponent(entry).exists()).toBe(false)
  })
})

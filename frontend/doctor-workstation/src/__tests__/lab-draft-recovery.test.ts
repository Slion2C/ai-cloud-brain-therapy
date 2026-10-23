import {beforeEach,afterEach,describe,it,expect,vi} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import LabWorkspaceView from '@/views/LabWorkspaceView.vue'
const mocks=vi.hoisted(()=>({detail:vi.fn(),catalog:vi.fn(),tasks:vi.fn(),related:vi.fn(),save:vi.fn(),token:vi.fn(),push:vi.fn(),replace:vi.fn()}))
vi.mock('@/api/lab',()=>({labApi:mocks}))
vi.mock('@/api/client',()=>({getDoctorInfo:()=>({id:8}),getDoctorToken:()=>mocks.token()}))
vi.mock('vue-router',()=>({useRoute:()=>({params:{id:'1'},query:{},path:'/lab-orders/1/result'}),useRouter:()=>({push:mocks.push,replace:mocks.replace})}))
const data={sampling:{collectedAt:null,dateSource:'',sampleType:'blood',timing:'UNKNOWN',method:'',patientVerified:true},metrics:[],verificationNote:'',summary:'server summary',interpretation:'manual report'}
const key='lab-record-draft:8:1'
function render(){return mount(LabWorkspaceView,{global:{stubs:{RouterLink:{template:'<a><slot /></a>'}}}})}
beforeEach(()=>{
  vi.useFakeTimers();vi.clearAllMocks();sessionStorage.clear();mocks.token.mockReturnValue('test-token')
  mocks.detail.mockResolvedValue({order:{orderId:1,patientId:2,patientName:'Synthetic',status:'PROCESSING',itemName:'CBC'},profile:'CBC',workspace:{version:1,confirmed:true,data},attachments:[],result:null})
  mocks.catalog.mockResolvedValue([]);mocks.tasks.mockResolvedValue([]);mocks.related.mockResolvedValue([])
  mocks.save.mockImplementation(async(_id,version,value)=>({version:version+1,confirmed:true,data:value}))
})
afterEach(()=>vi.useRealTimers())
describe('Lab draft preservation',()=>{
  it('does not request a catalog when the server has no lab profile',async()=>{
    mocks.detail.mockResolvedValueOnce({order:{orderId:1,patientId:2,patientName:'Synthetic',status:'PROCESSING',itemName:'未配置项目'},profile:null,workspace:{version:1,confirmed:true,data},attachments:[],result:null})
    const view=render();await flushPromises()
    expect(mocks.catalog).not.toHaveBeenCalled()
    expect(view.text()).toContain('尚未配置结构化检验类型')
    view.unmount()
  })

  it('restores unsynced writing after navigation and saves it to the server',async()=>{
    let view=render();await flushPromises()
    expect(view.get('[aria-label="检验指标与趋势工作区"]').find('.lab-structured-data').isVisible()).toBe(true)
    expect(view.get('[aria-label="外院报告资料工作区"]').attributes('style')).toContain('display: none')
    await view.findAll('button').find(b=>b.text()==='外院报告')!.trigger('click')
    expect(view.get('[aria-label="外院报告资料工作区"]').attributes('style')||'').not.toContain('display: none')
    await view.findAll('button').find(b=>b.text()==='本次指标')!.trigger('click')
    expect(view.get('[aria-label="检验报告与 AI 工作区"]').text()).toContain('生成 AI 报告草稿')
    await view.get('[aria-label="结果摘要"]').setValue('unsynced physician text')
    view.unmount();expect(JSON.parse(sessionStorage.getItem(key)!).data.summary).toBe('unsynced physician text')
    view=render();await flushPromises();expect((view.get('[aria-label="结果摘要"]').element as HTMLTextAreaElement).value).toBe('unsynced physician text')
    await view.findAll('button').find(b=>b.text()==='保存草稿')!.trigger('click');await flushPromises()
    expect(mocks.save).toHaveBeenCalledWith(1,1,expect.objectContaining({summary:'unsynced physician text'}));view.unmount()
  })
  it('does not automatically overwrite a newer server version',async()=>{
    sessionStorage.setItem(key,JSON.stringify({version:0,dirty:true,data:{...data,summary:'older local text'}}))
    const view=render();await flushPromises();await vi.advanceTimersByTimeAsync(3000)
    expect(view.text()).toContain('服务器存在较新版本');expect(mocks.save).not.toHaveBeenCalled()
    expect(JSON.parse(sessionStorage.getItem(key)!).data.summary).toBe('older local text')
    await view.findAll('button').find(b=>b.text()==='使用服务器稿')!.trigger('click')
    expect((view.get('[aria-label="结果摘要"]').element as HTMLTextAreaElement).value).toBe('server summary');view.unmount()
  })
  it('does not recreate a cleared cache during logout unmount',async()=>{
    const view=render();await flushPromises();await view.get('[aria-label="结果摘要"]').setValue('private draft')
    mocks.token.mockReturnValue(null);sessionStorage.removeItem(key);view.unmount()
    expect(sessionStorage.getItem(key)).toBeNull()
  })
})

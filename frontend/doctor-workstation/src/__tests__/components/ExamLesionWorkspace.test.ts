import {describe,it,expect,vi,beforeEach,afterEach} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import ExamLesionWorkspace from '@/components/exam/ExamLesionWorkspace.vue'
import {examAiRequest} from '@/api/client'
import type {LesionSession} from '@/types/examLesion'
vi.mock('@/api/client',()=>({examAiRequest:vi.fn(),getDoctorInfo:()=>({id:9})}))
const wrappers:ReturnType<typeof mount>[]=[]
const render=(readonly=false)=>{const w=mount(ExamLesionWorkspace,{props:{orderId:8,patientName:'患者A',readonly}});wrappers.push(w);return w}
function session(status='DETECTED'):LesionSession{return {enabled:true,status,version:1,phase:'检测完成，请核对',pixelsReviewed:true,patientConfirmed:true,seriesId:'s1',import:{batchId:'b1',patientIdentifier:'PID',series:[{id:'s1',batch:'b1',shape:[100,100,30],spacing:[1,1,2],orientation:[1,0,0,0,1,0],affineLps:[],burnedInFlag:false,digest:'x'}]},lesions:[{lesionId:'L1',box:[10,10,2,20,20,5],confidence:.2,origin:'DETECTOR',mask:null,anatomy:'肺',description:'疑似结节',measurement:'',lowConfidence:true}]}}
beforeEach(()=>{vi.resetAllMocks();sessionStorage.clear()})
afterEach(()=>{wrappers.splice(0).forEach(w=>w.unmount());vi.useRealTimers()})
function api(s:LesionSession){vi.mocked(examAiRequest).mockImplementation(async(_id,path)=>path.includes('/slices/')?{dataUrl:'data:image/png;base64,AQ=='}:s as any)}
describe('DICOM lesion workflow',()=>{
  it('shows unavailable service without pretending to detect lesions',async()=>{api({...session(),enabled:false,status:'EMPTY',import:undefined,lesions:[]});const w=render();await flushPromises();expect(w.text()).toContain('尚未启用');expect(w.findAll('button').find(b=>b.text()==='检测肺结节')!.attributes('disabled')).toBeDefined();expect(w.emitted('adopted')).toBeUndefined()})
  it('blocks retrieval before doctor confirmation and shows low confidence separately',async()=>{api(session());const w=render();await flushPromises();expect(w.text()).toContain('低置信度');expect(w.text()).toContain('不是临床长径');expect(w.findAll('button').find(b=>b.text()==='检索相似病例')!.attributes('disabled')).toBeDefined();await w.findAll('button').find(b=>b.text()==='确认本次病灶')!.trigger('click');await flushPromises();expect(examAiRequest).toHaveBeenCalledWith(8,'lesions/confirm',{version:1,lesions:session().lesions})})
  it('revokes old report when ROI text changes and retains unsynced local draft',async()=>{api(session('CONFIRMED'));const w=render();await flushPromises();vi.mocked(examAiRequest).mockResolvedValue({...session('CANCELLED'),version:2});await w.find('.lesion-row textarea').setValue('医生更正');await flushPromises();expect(examAiRequest).toHaveBeenCalledWith(8,'lesions/cancel',{version:1});expect(w.emitted('invalidated')).toBeDefined();expect(sessionStorage.getItem('exam-lesion-draft:9:8')).toContain('医生更正')})
  it('keeps archived studies read only',async()=>{api(session());const w=render(true);await flushPromises();expect(w.find('input[type=file]').exists()).toBe(false);expect(w.find('.lesion-row textarea').attributes('disabled')).toBeDefined();expect(w.text()).not.toContain('确认本次病灶')})
  it('shows progress while persisted detection is running',async()=>{vi.useFakeTimers();api({...session('RUNNING'),phase:'三维肺结节检测'});const w=render();await flushPromises();expect(w.find('[role=status]').text()).toContain('三维肺结节检测');await vi.advanceTimersByTimeAsync(4000);expect(w.find('[role=status]').text()).toContain('4 秒')})
})

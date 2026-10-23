import { ref, reactive, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchExamDoctorOrders, startExamOrder } from '@/api/client'
import type { ExamDoctorOrder, ExamOrderStatus } from '@/types'

type TabKey = ExamOrderStatus | 'ALL'

export function useExamOrderList() {
  const loading = ref(false)
  const keyword = ref('')
  const activeTab = ref<TabKey>('PENDING')

  const tabData = reactive<Record<TabKey, ExamDoctorOrder[]>>({
    PENDING: [],
    PROCESSING: [],
    COMPLETED: [],
    ALL: [],
  })

  const countTabs = computed(() => [
    { key: 'PENDING' as TabKey, label: '待检查', count: tabData.PENDING.length },
    { key: 'PROCESSING' as TabKey, label: '检查中', count: tabData.PROCESSING.length },
    { key: 'COMPLETED' as TabKey, label: '已完成', count: tabData.COMPLETED.length },
    { key: 'ALL' as TabKey, label: '全部', count: tabData.ALL.length },
  ])

  const filteredOrders = computed<ExamDoctorOrder[]>(() => {
    let list = tabData[activeTab.value]
    const kw = keyword.value.trim().toLowerCase()
    if (kw) {
      list = list.filter(o =>
        (o.patientName || '').toLowerCase().includes(kw) ||
        (o.itemName || '').toLowerCase().includes(kw) ||
        (o.orderNo || '').toLowerCase().includes(kw),
      )
    }
    return list
  })

  const emptyDesc = computed(() => {
    if (keyword.value.trim()) return '未找到匹配的申请，请尝试其他关键词'
    const map: Record<TabKey, string> = {
      PENDING: '暂无待处理的检查申请',
      PROCESSING: '暂无进行中的检查',
      COMPLETED: '暂无已完成记录',
      ALL: '暂无检查申请记录',
    }
    return map[activeTab.value]
  })

  function loadTab(status: TabKey, kw?: string) {
    const params: { status?: ExamOrderStatus; keyword?: string } = {}
    if (status !== 'ALL') params.status = status
    if (kw?.trim()) params.keyword = kw.trim()

    loading.value = true
    return fetchExamDoctorOrders(params)
      .then(res => { tabData[status] = res || [] })
      .catch(err => {
        console.error('加载检查申请失败', err)
        tabData[status] = []
      })
      .finally(() => { loading.value = false })
  }

  function refresh() {
    const kw = keyword.value.trim()
    if (kw) {
      return loadTab(activeTab.value, kw)
    }
    loading.value = true
    return Promise.all([
      fetchExamDoctorOrders({ status: 'PENDING' }),
      fetchExamDoctorOrders({ status: 'PROCESSING' }),
      fetchExamDoctorOrders({ status: 'COMPLETED' }),
    ])
      .then(([pending, processing, completed]) => {
        tabData.PENDING = pending || []
        tabData.PROCESSING = processing || []
        tabData.COMPLETED = completed || []
        tabData.ALL = [...tabData.PENDING, ...tabData.PROCESSING, ...tabData.COMPLETED]
      })
      .catch(err => { console.error('加载检查申请失败', err) })
      .finally(() => { loading.value = false })
  }

  let searchTimer: ReturnType<typeof setTimeout> | null = null
  function onSearchInput() {
    if (searchTimer) clearTimeout(searchTimer)
    searchTimer = setTimeout(() => refresh(), 300)
  }

  function switchTab(key: TabKey) {
    activeTab.value = key
    if (tabData[key].length === 0 && !keyword.value.trim()) {
      loadTab(key)
    }
  }

  async function handleStart(order: ExamDoctorOrder, deviceId: number): Promise<boolean> {
    try {
      await startExamOrder(order.orderId, deviceId)
      ElMessage.success('已开始检查')
      order.status = 'PROCESSING'
      await Promise.all([
        loadTab('PENDING'),
        loadTab('PROCESSING'),
        loadTab('ALL'),
      ])
      return true
    } catch (err: any) {
      ElMessage.error(err?.message || '操作失败')
      return false
    }
  }

  return {
    loading,
    keyword,
    activeTab,
    tabData,
    countTabs,
    filteredOrders,
    emptyDesc,
    refresh,
    loadTab,
    switchTab,
    onSearchInput,
    handleStart,
  }
}

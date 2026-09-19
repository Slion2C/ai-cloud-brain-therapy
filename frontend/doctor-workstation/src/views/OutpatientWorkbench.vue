<template>
  <div class="workbench">
    <!-- ═══ 左栏：候诊队列（固定 + 内部滚动） ═══ -->
    <aside class="queue-pane">
      <header class="queue-header">
        <h3>候诊队列</h3>
        <span class="queue-count">{{ filteredPatients.length }} 位</span>
      </header>

      <div class="queue-filters">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="wb-search" class="visually-hidden">搜索患者</label>
          <input id="wb-search" type="text" v-model="searchQuery" placeholder="姓名或主诉…" class="search-input" />
        </div>
        <div class="risk-filter">
          <label for="risk-filter" class="visually-hidden">风险筛选</label>
          <select id="risk-filter" v-model="riskFilter" class="risk-filter-select">
            <option v-for="f in riskFilters" :key="f.value" :value="f.value">{{ f.label }}</option>
          </select>
        </div>
      </div>

      <div v-if="loading" class="state-box">
        <div class="spinner"></div>
        <p>加载中…</p>
      </div>
      <div v-else-if="filteredPatients.length === 0" class="state-box">
        <h3>暂无匹配患者</h3>
        <p>尝试调整筛选条件</p>
      </div>
      <ul v-else class="queue-list" role="listbox" aria-label="候诊患者列表">
        <li
          v-for="p in sortedPatients"
          :key="p.id"
          class="queue-item"
          :class="{ active: selectedId === p.id, ['risk-' + p.risk]: true }"
          role="option"
          :aria-selected="selectedId === p.id"
          @click="selectPatient(p.id)"
        >
          <div class="queue-avatar" :class="['risk-' + p.risk]">{{ p.name[0] }}</div>
          <div class="queue-info">
            <div class="queue-name">
              <span>{{ p.name }}</span>
              <span class="queue-no">{{ p.queNo }} 号</span>
            </div>
            <div class="queue-detail">{{ p.complaint }}</div>
            <div class="queue-meta">
              <span class="status-tag" :class="p.status">{{ statusText(p.status) }}</span>
              <span v-if="draftCache[p.patientId]" class="draft-pill" :title="'该患者有未保存草稿'">草稿</span>
            </div>
          </div>
        </li>
      </ul>
    </aside>

    <!-- ═══ 右栏：问诊主区（聊天应用布局） ═══ -->
    <section class="work-pane">
      <!-- 未选患者：空状态 -->
      <div v-if="!currentPatient" class="state-empty">
        <svg viewBox="0 0 24 24" width="48" height="48" fill="none" stroke="var(--muted)" stroke-width="1.3"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>
        <h3>从左侧选择患者开始接诊</h3>
        <p>问诊记录与病历草稿将实时同步</p>
      </div>

      <template v-else>
        <!-- 1. 顶部摘要栏（sticky） -->
        <header class="summary-bar">
          <div class="summary-main">
            <div class="summary-id">
              <div class="summary-avatar" :class="['risk-' + currentPatient.risk]">{{ currentPatient.name[0] }}</div>
              <div class="summary-text">
                <div class="summary-line1">
                  <h2>{{ currentPatient.name }}</h2>
                  <span class="risk-pill" :class="['risk-' + currentPatient.risk]">
                    <span class="risk-dot"></span>
                    {{ currentPatient.risk === 'high' ? '高风险' : currentPatient.risk === 'mid' ? '中风险' : '低风险' }}
                  </span>
                </div>
                <div class="summary-line2">
                  <span>{{ currentPatient.gender }} · {{ currentPatient.age }} 岁</span>
                  <span class="dot-sep">·</span>
                  <span class="summary-complaint">{{ currentPatient.complaint }}</span>
                  <span v-if="currentPatient.allergy" class="allergy-chip">
                    <svg viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.5" width="10" height="10" aria-hidden="true"><circle cx="6" cy="6" r="4.5"/><path d="M6 4v3M6 8.5v.5"/></svg>
                    过敏 {{ currentPatient.allergy }}
                  </span>
                </div>
              </div>
            </div>
            <div class="summary-actions">
              <!-- 始终显示的核心按钮 -->
              <button
                type="button"
                class="action-btn primary"
                :disabled="visitConfirmed"
                @click="confirmVisit"
              >
                <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12" aria-hidden="true"><path d="M2 7l3 3 7-7"/></svg>
                <span class="action-btn-text">{{ visitConfirmed ? '已完成' : '完成就诊' }}</span>
              </button>

              <!-- 更多操作下拉菜单 -->
              <div class="more-wrap" ref="moreRef">
                <button type="button" class="action-btn more-btn" @click="moreOpen = !moreOpen" title="更多操作">
                  <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><circle cx="7" cy="3" r="1"/><circle cx="7" cy="7" r="1"/><circle cx="7" cy="11" r="1"/></svg>
                </button>
                <div v-if="moreOpen" class="more-dropdown" @click="moreOpen = false">
                  <button type="button" class="more-item" @click="toggleChat">
                    <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M3 3h8a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H7l-2 2v-2H3a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z"/></svg>
                    对话面板
                    <span class="more-status" :class="{ on: chatVisible }">{{ chatVisible ? '显示' : '隐藏' }}</span>
                  </button>
                  <button type="button" class="more-item" @click="detailExpanded = !detailExpanded">
                    <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M2 4h10M2 7h10M2 10h7"/></svg>
                    {{ detailExpanded ? '收起详情' : '患者详情' }}
                  </button>
                  <button type="button" class="more-item" @click="openOrderDrawer">
                    <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M2 3h10M2 7h10M2 11h6"/></svg>
                    开单
                    <span v-if="patientOrders.length > 0" class="more-badge">{{ patientOrders.length }}</span>
                  </button>
                  <button type="button" class="more-item" @click="openRxDrawer">
                    <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M3 2h8v10H3z"/><path d="M5 6h4M5 9h3"/></svg>
                    处方
                    <span v-if="drugs.length > 0" class="more-badge">{{ drugs.length }}</span>
                  </button>
                  <button type="button" class="more-item" @click="toggleRecord">
                    <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M2 3h10M2 7h10M2 11h6"/></svg>
                    病历草稿
                    <span class="more-status" :class="{ on: recordVisible }">{{ recordVisible ? '显示' : '隐藏' }}</span>
                    <span v-if="!recordVisible && hasRecordChanges" class="more-badge warn">!</span>
                  </button>
                </div>
              </div>
            </div>
          </div>

          <!-- 渐进式披露：患者详情（默认折叠） -->
          <div v-show="detailExpanded" id="detail-panel" class="detail-panel">
            <div v-if="aiRiskAlert" class="ai-alert" role="alert">
              <span class="ai-alert-label">AI 风险</span>
              <span class="ai-alert-text">{{ aiRiskAlert }}</span>
            </div>
            <div class="detail-grid">
              <div class="detail-col">
                <h6>本次检查 / 检验</h6>
                <div v-if="patientOrders.length === 0" class="empty-hint">尚无检查/检验</div>
                <ul v-else class="detail-list">
                  <li v-for="o in patientOrders" :key="o.id" class="detail-item clickable" @click="showOrderDetail(o)">
                    <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '检查' }}</span>
                    <span class="detail-item-name">{{ o.itemName || o.category }}</span>
                    <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'">{{ o.status === 'completed' ? '已完成' : '待结果' }}</span>
                  </li>
                </ul>
              </div>
              <div class="detail-col">
                <h6>历史病历</h6>
                <div v-if="patientRecords.length === 0" class="empty-hint">尚无历史病历</div>
                <ul v-else class="detail-list">
                  <li v-for="r in patientRecords.slice(0, 4)" :key="r.id" class="detail-item clickable" @click="showRecordDetail(r)">
                    <span class="detail-item-date">{{ formatDate(r.createdAt) }}</span>
                    <span class="detail-item-name">{{ r.fields.diagnosis || '(无诊断)' }}</span>
                  </li>
                </ul>
              </div>
            </div>
          </div>
        </header>

        <!-- 2. 主工作区：对话流 + 病历草稿（chat 布局） -->
        <div class="workspace" ref="workspaceRef">
          <!-- 左侧：问诊对话 -->
          <div class="ws-chat" :style="{ flex: chatFlex }" v-show="chatVisible">
            <ChatPanel
              :patient-id="currentPatient?.patientId"
              :patient-name="currentPatient?.name"
              :messages="localMessages"
              :classifying-ids="classifyingIds"
              :speaker-summary="speakerSummary"
              :loading="generating"
              @send-message="onSendMessage"
              @edit-message="onEditMessage"
              @delete-message="onDeleteMessage"
              @flip-speaker="onFlipSpeaker"
            />
          </div>

          <!-- 可拖拽分隔线 -->
          <div
            class="resize-handle"
            :class="{ collapsed: chatVisible !== recordVisible }"
            @mousedown="startResize"
            v-show="chatVisible && recordVisible"
          ></div>

          <!-- 右侧：病历草稿（内嵌表单，AI 填充为辅助） -->
          <aside class="ws-record" :style="{ flex: recordFlex }" v-show="recordVisible">
            <div class="record-header">
              <div class="record-header-left">
                <h4>病历草稿</h4>
              </div>
              <div class="record-tools">
                <span v-if="generating" class="record-status loading">AI 生成中</span>
                <span v-else-if="hasRecordChanges" class="record-status unsaved">未保存</span>
                <span v-else-if="currentRecordSaved" class="record-status saved">已保存</span>
                <button
                  type="button"
                  class="btn btn-secondary btn-sm"
                  :disabled="generating || localMessages.length === 0"
                  @click="onGenerate"
                  :title="localMessages.length === 0 ? '先在左侧与患者对话后再使用 AI 填充' : '基于对话自动填充表单'"
                  :aria-busy="generating"
                >
                  <span v-if="generating" class="spinner spinner-sm" aria-hidden="true"></span>
                  {{ generating ? '分析中…' : 'AI 填充' }}
                </button>
              </div>
            </div>

            <!-- 加载态 -->
            <div v-if="generating" class="record-loading">
              <div class="spinner" aria-hidden="true"></div>
              <p class="loading-title">AI 正在分析对话…</p>
              <p class="loading-hint">通常需要 1.5-2.5 秒</p>
            </div>

            <!-- 草稿编辑表单（默认显示空表单，医生可直接手写） -->
            <form v-else class="record-form" @submit.prevent="onSaveRecord">
              <div v-if="recordErrors.length" class="alert-danger" role="alert">
                <span aria-hidden="true">⚠</span>
                <div>
                  <div v-for="err in recordErrors" :key="err">{{ err }}</div>
                </div>
              </div>

              <div class="field-group">
                <label for="rec-complaint" class="required">主诉</label>
                <textarea
                  id="rec-complaint"
                  v-model="recordForm.chiefComplaint"
                  rows="2"
                  :aria-invalid="isRecordInvalid('chiefComplaint')"
                  placeholder="主要症状、持续时间"
                ></textarea>
              </div>

              <div class="field-group">
                <label for="rec-present" class="required">现病史</label>
                <textarea
                  id="rec-present"
                  v-model="recordForm.presentHistory"
                  rows="4"
                  :aria-invalid="isRecordInvalid('presentHistory')"
                  placeholder="起病、演变、伴随症状"
                ></textarea>
              </div>

              <div class="field-group">
                <label for="rec-past">既往史</label>
                <textarea
                  id="rec-past"
                  v-model="recordForm.pastHistory"
                  rows="2"
                  placeholder="既往疾病、过敏、手术"
                ></textarea>
              </div>

              <div class="field-group">
                <label for="rec-physical">体格检查</label>
                <textarea
                  id="rec-physical"
                  v-model="recordForm.physicalExam"
                  rows="2"
                  placeholder="阳性体征、阴性体征"
                ></textarea>
              </div>

              <div class="field-group">
                <label for="rec-diagnosis" class="required">初步诊断</label>
                <textarea
                  id="rec-diagnosis"
                  v-model="recordForm.diagnosis"
                  rows="2"
                  :aria-invalid="isRecordInvalid('diagnosis')"
                  placeholder="初步临床诊断"
                ></textarea>
              </div>

              <footer class="record-footer">
                <span class="draft-hint">医生可任意编辑</span>
                <button type="button" class="btn btn-ghost btn-sm" @click="onRecordReset">放弃</button>
                <button type="submit" class="btn btn-primary btn-sm">保存病历</button>
              </footer>
            </form>
          </aside>
        </div>
      </template>
    </section>

    <!-- ═══ 抽屉：开单 ═══ -->
    <Teleport to="body">
      <Transition name="drawer">
        <div v-if="orderDrawerOpen" class="drawer-mask" @click.self="closeOrderDrawer">
          <aside class="drawer" role="dialog" aria-modal="true" aria-label="开单">
            <header class="drawer-header">
              <h3>开具检查 / 检验</h3>
              <button type="button" class="drawer-close" @click="closeOrderDrawer" aria-label="关闭">×</button>
            </header>

            <div class="drawer-body">
              <div class="order-type-tabs">
                <button type="button" class="order-type-btn" :class="{ active: orderType === 'exam' }" @click="orderType = 'exam'">
                  <span class="order-type-name">检查</span>
                  <span class="order-type-count">{{ totalExamItems }} 项</span>
                </button>
                <button type="button" class="order-type-btn" :class="{ active: orderType === 'lab' }" @click="orderType = 'lab'">
                  <span class="order-type-name">检验</span>
                  <span class="order-type-count">{{ totalLabItems }} 项</span>
                </button>
              </div>

              <div class="order-search">
                <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="13" height="13" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
                <input v-model="orderSearch" type="text" :placeholder="'搜索' + (orderType === 'exam' ? '检查' : '检验') + '项目…'" class="order-search-input" />
              </div>

              <div class="order-groups">
                <div v-for="(g, gKey) in filteredOrderGroups" :key="gKey" class="order-group">
                  <h5>{{ g.label }} <span class="muted">{{ g.items.length }} 项</span></h5>
                  <div class="order-grid">
                    <label
                      v-for="item in g.items"
                      :key="item.id"
                      class="order-checkbox"
                      :class="{ 'is-ordered': isItemAlreadyOrdered(item) }"
                      :title="isItemAlreadyOrdered(item) ? '本次已开单，不可重复开' : ''"
                    >
                      <input
                        type="checkbox"
                        :value="item.id"
                        v-model="selectedOrders"
                        :disabled="isItemAlreadyOrdered(item)"
                      />
                      <span>{{ item.name }}</span>
                      <span v-if="isItemAlreadyOrdered(item)" class="already-ordered-tag">已开</span>
                    </label>
                  </div>
                </div>
                <div v-if="filteredOrderGroups.length === 0" class="empty-hint">未找到匹配项目，尝试其他关键词</div>
              </div>
            </div>

            <footer class="drawer-footer">
              <div v-if="selectedOrders.length > 0" class="selected-list">
                <span class="selected-label">已选 {{ selectedOrders.length }}：</span>
                <span v-for="sid in selectedOrders" :key="sid" class="selected-chip" @click="selectedOrders = selectedOrders.filter(s => s !== sid)">
                  {{ getItemName(sid) }} <span class="chip-remove">×</span>
                </span>
              </div>
              <div class="drawer-actions">
                <div class="form-row" style="flex:1; min-width: 200px;">
                  <label>检查目的</label>
                  <input v-model="orderNotes" type="text" placeholder="如：急诊头颅 CT 排除脑出血" />
                </div>
                <button class="btn btn-ghost" @click="selectedOrders = []; orderNotes = ''">清空</button>
                <button class="btn btn-primary" :disabled="selectedOrders.length === 0" @click="submitOrders">
                  确认开单 ({{ selectedOrders.length }})
                </button>
              </div>
            </footer>
          </aside>
        </div>
      </Transition>
    </Teleport>

    <!-- ═══ 抽屉：处方 ═══ -->
    <Teleport to="body">
      <Transition name="drawer">
        <div v-if="rxDrawerOpen" class="drawer-mask" @click.self="closeRxDrawer">
          <aside class="drawer" role="dialog" aria-modal="true" aria-label="处方">
            <header class="drawer-header">
              <h3>{{ rxReadonly ? '查看处方' : '开具处方' }}</h3>
              <button type="button" class="drawer-close" @click="closeRxDrawer" aria-label="关闭">×</button>
            </header>

            <div class="drawer-body">
              <div v-if="rxReadonly" class="rx-readonly-banner">
                <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><path d="M8 2v12M2 8h12"/></svg>
                已有处方（{{ rxExistingPrescription?.prescriptionNo }}），仅可查看
              </div>
              <div v-if="!rxReadonly" class="rx-ai-bar">
                <button type="button" class="btn btn-primary btn-sm" :disabled="aiRxGenerating" @click="generateAiPrescription">
                  <span v-if="aiRxGenerating" class="spinner spinner-sm" aria-hidden="true"></span>
                  {{ aiRxGenerating ? 'AI 分析中…' : 'AI 智能开方' }}
                </button>
                <button type="button" class="btn btn-accent btn-sm" :disabled="auditStatus === 'pending' || !drugs.some(d => d.name.trim())" @click="auditPrescription">
                  <span v-if="auditStatus === 'pending'" class="spinner spinner-sm" aria-hidden="true"></span>
                  {{ auditStatus === 'pending' ? '审核中…' : 'AI 处方审核' }}
                </button>
                <span class="rx-ai-hint">基于患者主诉与诊断智能推荐处方</span>
              </div>

              <div v-if="aiRxDraft.length > 0" class="rx-review-panel">
                <div class="rx-review-header">
                  <h5>AI 推荐处方 ({{ aiRxDraft.length }} 种药品)</h5>
                  <div class="rx-review-actions">
                    <button class="btn btn-ghost btn-sm" @click="acceptAllAiRx">全部接受</button>
                    <button class="btn btn-ghost btn-sm" @click="rejectAllAiRx">全部拒绝</button>
                    <button class="btn btn-ghost btn-sm" @click="aiRxDraft = []">×</button>
                  </div>
                </div>
                <div v-for="(rx, idx) in aiRxDraft" :key="'ai-' + idx" class="rx-review-item" :class="{ accepted: rx.accepted, rejected: rx.rejected }">
                  <div class="rx-review-main">
                    <div class="rx-review-name">{{ rx.name }} <span class="rx-review-spec">{{ rx.spec }}</span></div>
                    <div class="rx-review-meta">{{ rx.dosage }} · {{ rx.frequency }} · {{ rx.route }}</div>
                    <div v-if="rx.reason" class="rx-review-reason">{{ rx.reason }}</div>
                  </div>
                  <div class="rx-review-btns">
                    <button v-if="!rx.accepted && !rx.rejected" class="btn btn-sm btn-primary" @click="acceptAiRx(idx)">接受</button>
                    <button v-if="!rx.accepted && !rx.rejected" class="btn btn-sm btn-secondary" @click="rejectAiRx(idx)">拒绝</button>
                    <span v-if="rx.accepted" class="rx-status accepted">已接受</span>
                    <span v-if="rx.rejected" class="rx-status rejected">已拒绝</span>
                  </div>
                </div>
              </div>

              <div v-for="(drug, idx) in drugs" :key="idx" class="drug-entry" :class="{ readonly: rxReadonly }">
                <div class="de-row-1">
                  <input v-model="drug.name" type="text" placeholder="药品名称" class="de-name" :disabled="rxReadonly" />
                  <input v-model="drug.spec" type="text" placeholder="规格" class="de-spec" :disabled="rxReadonly" />
                  <button v-if="drugs.length > 1 && !rxReadonly" class="de-del" @click="removeDrug(idx)">×</button>
                </div>
                <div class="de-row-2">
                  <input v-model="drug.dosage" type="text" placeholder="用量" class="de-dosage" :disabled="rxReadonly" />
                  <select v-model="drug.frequency" class="de-freq" :disabled="rxReadonly">
                    <option>每日 1 次</option><option>每日 2 次</option><option>每日 3 次</option>
                    <option>每 8 小时</option><option>睡前 1 次</option>
                  </select>
                  <select v-model="drug.route" class="de-route" :disabled="rxReadonly">
                    <option>口服</option><option>静脉滴注</option><option>外用</option>
                  </select>
                </div>
              </div>
              <button v-if="!rxReadonly" class="add-drug-btn" @click="addDrug">+ 添加药品</button>
            </div>

            <!-- AI 处方审核结果 -->
            <div v-if="auditResult" class="audit-panel" :class="'audit-' + auditRiskClass">
              <div class="audit-header">
                <span class="audit-badge" :class="'badge-' + auditRiskClass">{{ auditResult.riskLevel }}</span>
                <span class="audit-verdict">{{ auditResult.reviewResult }}</span>
                <button class="audit-close" @click="dismissAudit" title="关闭">×</button>
              </div>
              <div class="audit-suggestion">{{ auditResult.reviewSuggestion }}</div>
              <div v-if="auditResult.interactions?.length" class="audit-section">
                <h6 class="audit-section-title">药物相互作用</h6>
                <div v-for="(item, idx) in auditResult.interactions" :key="'int-' + idx" class="audit-item" :class="'risk-' + item.risk">
                  <span class="audit-item-tag" :class="'tag-' + item.risk">{{ item.risk }}风险</span>
                  <div class="audit-item-body"><strong>{{ item.drugs }}</strong><p>{{ item.description }}</p></div>
                </div>
              </div>
              <div v-if="auditResult.allergyRisks?.length" class="audit-section">
                <h6 class="audit-section-title">过敏风险</h6>
                <div v-for="(item, idx) in auditResult.allergyRisks" :key="'alg-' + idx" class="audit-item risk-高">
                  <span class="audit-item-tag tag-高">{{ item.risk }}风险</span>
                  <div class="audit-item-body"><strong>{{ item.drug }}</strong><p>{{ item.description }}</p></div>
                </div>
              </div>
            </div>

            <footer class="drawer-footer">
              <div v-if="rxReadonly" class="rx-readonly-tip">已有处方，不可修改</div>
              <div v-else class="drawer-actions">
                <span class="muted">共 {{ drugs.length }} 种</span>
                <button class="btn btn-secondary" @click="savePrescriptionDraft">暂存</button>
                <button class="btn btn-primary" :disabled="submittingRx || !canSubmitAudit" :title="submitBtnTitle" @click="submitPrescription">
                  {{ submittingRx ? '提交中…' : '提交处方' }}
                </button>
              </div>
            </footer>
          </aside>
        </div>
      </Transition>
    </Teleport>

    <!-- AI 审核中提示（保留 Mock 节奏） -->
    <Teleport to="body">
      <div v-if="showAiModal" class="ai-modal-mask" role="dialog" aria-modal="true">
        <div class="ai-modal">
          <div class="spinner"></div>
          <p class="ai-modal-title">AI 处方审核中</p>
          <p class="ai-modal-hint">正在分析药物相互作用及用药风险</p>
        </div>
      </div>
    </Teleport>

    <!-- Toast -->
    <Teleport to="body">
      <div class="toast" :class="[toastType, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>

    <!-- ═══ 订单详情弹窗 ═══ -->
    <Teleport to="body">
      <div v-if="orderDetailVisible" class="drawer-mask" @click.self="orderDetailVisible = false">
        <aside class="drawer-sm" role="dialog" aria-modal="true" aria-label="订单详情">
          <header class="drawer-header">
            <h3>{{ selectedOrder?.type === 'lab' ? '检验' : '检查' }}详情</h3>
            <button type="button" class="drawer-close" @click="orderDetailVisible = false" aria-label="关闭">×</button>
          </header>
          <div class="drawer-body" v-if="selectedOrder">
            <dl class="detail-pairs">
              <div class="pair"><dt>项目名称</dt><dd>{{ selectedOrder.itemName || selectedOrder.category }}</dd></div>
              <div class="pair"><dt>类型</dt><dd>{{ selectedOrder.type === 'lab' ? '检验' : '检查' }}</dd></div>
              <div class="pair"><dt>单号</dt><dd>{{ selectedOrder.orderNo || '-' }}</dd></div>
              <div class="pair"><dt>临床诊断</dt><dd>{{ selectedOrder.clinicalDiagnosis || '-' }}</dd></div>
              <div class="pair"><dt>检查目的</dt><dd>{{ selectedOrder.purpose || '-' }}</dd></div>
              <div class="pair"><dt>备注</dt><dd>{{ selectedOrder.remark || '-' }}</dd></div>
              <div class="pair"><dt>状态</dt><dd><span class="status-tag" :class="selectedOrder.status === 'completed' ? 'done' : 'wait'">{{ selectedOrder.status === 'completed' ? '已完成' : '待结果' }}</span></dd></div>
              <div class="pair no-border"><dt>创建时间</dt><dd>{{ formatDate(selectedOrder.createdAt) || '-' }}</dd></div>
            </dl>
          </div>
        </aside>
      </div>
    </Teleport>

    <!-- ═══ 病历详情弹窗 ═══ -->
    <Teleport to="body">
      <div v-if="recordDetailVisible" class="drawer-mask" @click.self="recordDetailVisible = false">
        <aside class="drawer-sm" role="dialog" aria-modal="true" aria-label="病历详情">
          <header class="drawer-header">
            <h3>病历详情</h3>
            <button type="button" class="drawer-close" @click="recordDetailVisible = false" aria-label="关闭">×</button>
          </header>
          <div class="drawer-body" v-if="selectedRecord">
            <dl class="detail-pairs">
              <div class="pair"><dt>就诊时间</dt><dd>{{ formatDate(selectedRecord.createdAt) || '-' }}</dd></div>
              <div class="pair"><dt>主诉</dt><dd>{{ selectedRecord.fields?.chiefComplaint || '-' }}</dd></div>
              <div class="pair"><dt>现病史</dt><dd>{{ selectedRecord.fields?.presentHistory || '-' }}</dd></div>
              <div class="pair"><dt>既往史</dt><dd>{{ selectedRecord.fields?.pastHistory || '-' }}</dd></div>
              <div class="pair"><dt>体格检查</dt><dd>{{ selectedRecord.fields?.physicalExam || '-' }}</dd></div>
              <div class="pair"><dt>初步诊断</dt><dd class="diagnosis-text">{{ selectedRecord.fields?.diagnosis || '-' }}</dd></div>
              <div class="pair no-border"><dt>医生</dt><dd>{{ selectedRecord.fields?.doctorName || selectedRecord.fields?.doctorName || '-' }}</dd></div>
            </dl>
          </div>
        </aside>
      </div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useMedicalRecord } from '@/composables/useMedicalRecord'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'
import ChatPanel from '@/components/consultation/ChatPanel.vue'

const router = useRouter()
const route = useRoute()

// ═══ Composables ═══
const { fetchDoctorPatientQueue, completeDoctorVisit } = useDoctorPatient()
const { fetchExamItems, fetchLabItems, createExamOrder, createLabOrder, fetchDoctorExamOrders, fetchDoctorLabOrders } = useDoctorOrder()
const { saveConsultation, generateMedicalRecord, attributeSegments } = useDoctorConsultation()
const { saveMedicalRecord } = useDoctorConsultation()
const { checkPrescription, createPrescription, generatePrescription } = useDoctorPrescription()

// ═══ 候诊列表 ═══
const loading = ref(true)
const searchQuery = ref('')
const riskFilter = ref('all')
const selectedId = ref(null)
const riskFilters = [
  { value: 'all', label: '全部' },
  { value: 'high', label: '高风险' },
  { value: 'mid', label: '中风险' },
  { value: 'low', label: '低风险' },
]

// 从 API 获取的患者列表（映射到旧 Patient 形状以保持模板兼容）
const patients = ref([])

const filteredPatients = computed(() =>
  patients.value.filter(p => {
    if (searchQuery.value && !p.name.includes(searchQuery.value) && !p.complaint.includes(searchQuery.value)) return false
    if (riskFilter.value !== 'all' && p.risk !== riskFilter.value) return false
    return true
  })
)

const sortedPatients = computed(() => {
  const list = [...filteredPatients.value]
  const riskWeight = { high: 3, mid: 2, low: 1 }
  return list.sort((a, b) => riskWeight[b.risk] - riskWeight[a.risk] || a.queNo.localeCompare(b.queNo))
})

const currentPatient = computed(() =>
  selectedId.value ? patients.value.find(p => p.id === selectedId.value) : null
)

// ═══ 患者订单（来自 API） ═══
const patientOrders = ref([])

async function loadPatientOrders(patientId, registrationId) {
  if (!patientId) { patientOrders.value = []; return }
  try {
    const [examOrders, labOrders] = await Promise.all([
      fetchDoctorExamOrders({ patientId, registrationId }),
      fetchDoctorLabOrders({ patientId, registrationId }),
    ])
    patientOrders.value = [
      ...(examOrders || []).map(o => ({
        id: 'exam-' + o.orderId,
        orderId: o.orderId,
        orderNo: o.orderNo || '',
        patientId,
        type: 'exam',
        category: o.itemName || '',
        itemName: o.itemName || '',
        clinicalDiagnosis: o.clinicalDiagnosis || '',
        purpose: o.purpose || '',
        remark: o.remark || '',
        status: o.status === 'COMPLETED' ? 'completed' : 'pending',
        rawStatus: o.status || '',
        createdAt: o.createdAt || '',
      })),
      ...(labOrders || []).map(o => ({
        id: 'lab-' + o.orderId,
        orderId: o.orderId,
        orderNo: o.orderNo || '',
        patientId,
        type: 'lab',
        category: o.itemName || '',
        itemName: o.itemName || '',
        clinicalDiagnosis: o.clinicalDiagnosis || '',
        purpose: o.purpose || '',
        remark: o.remark || '',
        status: o.status === 'COMPLETED' ? 'completed' : 'pending',
        rawStatus: o.status || '',
        createdAt: o.createdAt || '',
      })),
    ]
  } catch {
    patientOrders.value = []
  }
}

const aiRiskAlert = computed(() => {
  if (!currentPatient.value) return ''
  if (currentPatient.value.risk === 'high') {
    return `${currentPatient.value.name} 高风险：年龄 ${currentPatient.value.age} 岁，${currentPatient.value.complaint}，建议优先完成头颅 CT 排查。`
  }
  if (currentPatient.value.allergy) {
    return `用药注意：患者对 ${currentPatient.value.allergy} 过敏，开方时需规避。`
  }
  return ''
})

function statusText(s) { return { wait: '待诊', treating: '就诊中', done: '已完成' }[s] || '' }

// ═══ 问诊对话：localStorage 持久化 ═══
const STORAGE_KEY = 'doctor-chat-messages'

function loadMessages(patientId, registrationId) {
  try {
    const raw = localStorage.getItem(`${STORAGE_KEY}-${patientId}-${registrationId}`)
    return raw ? JSON.parse(raw) : []
  } catch { return [] }
}

function saveMessages(patientId, registrationId, messages) {
  try {
    localStorage.setItem(`${STORAGE_KEY}-${patientId}-${registrationId}`, JSON.stringify(messages))
  } catch { /* localStorage 满则静默降级 */ }
}

function getInitialMessages(patientId, registrationId) {
  return loadMessages(patientId, registrationId)
}

// ═══ 草稿缓存（切换患者保留） ═══
const draftCache = ref({})

function hasUnsavedDraft(patientId, registrationId) {
  const cached = draftCache.value[patientId]
  if (!cached) return false
  const baseline = getInitialMessages(patientId, registrationId)
  return cached.length > baseline.length || cached.some((m, i) => {
    const base = baseline[i]
    return !base || m.id !== base.id || m.text !== base.text
  })
}

function selectPatient(id) {
  if (id === selectedId.value) return
  const prev = selectedId.value ? patients.value.find(q => q.id === selectedId.value) : null
  const prevPid = prev?.patientId ?? null
  if (prevPid && hasUnsavedDraft(prevPid, prev?.registrationId)) {
    if (!confirm('当前患者有未保存的问诊草稿，切换后可在原患者卡片上继续。是否继续切换？')) return
    draftCache.value[prevPid] = [...localMessages.value]
  }
  selectedId.value = id
}

// ═══ 工作区：对话 / 草稿布局 ═══
const workspaceRef = ref(null)
const moreRef = ref(null)
const moreOpen = ref(false)
onMounted(() => {
  function onDocClick(e) {
    if (moreRef.value && !moreRef.value.contains(e.target)) {
      moreOpen.value = false
    }
  }
  document.addEventListener('click', onDocClick)
})
const chatVisible = ref(true)
const recordVisible = ref(true)
const chatFlex = ref('1.4 1 0')
const recordFlex = ref('1 1 0')
let isResizing = false

function startResize(e) {
  isResizing = true
  const parent = workspaceRef.value
  if (!parent) return
  if (!recordVisible.value) recordVisible.value = true
  if (!chatVisible.value) chatVisible.value = true
  const rect = parent.getBoundingClientRect()
  function onMove(ev) {
    if (!isResizing) return
    const chatW = ev.clientX - rect.left
    const total = rect.width
    const handleW = 5
    let rRatio = (total - chatW - handleW) / total
    // 拖到左边界 → 用 v-show 完全隐藏聊天区
    if (rRatio > 0.92) {
      chatVisible.value = false
      recordFlex.value = '1 1 0'
      return
    }
    // 拖到右边界 → 用 v-show 完全隐藏记录区
    if (rRatio < 0.08) {
      recordVisible.value = false
      chatFlex.value = '1 1 0'
      return
    }
    // 中间范围：按比例分配
    if (!recordVisible.value) recordVisible.value = true
    if (!chatVisible.value) chatVisible.value = true
    const cRatio = Math.max(0, 1 - rRatio - handleW / total)
    chatFlex.value = `${cRatio} 1 0`
    recordFlex.value = `${rRatio} 1 0`
  }
  function onUp() {
    isResizing = false
    document.removeEventListener('mousemove', onMove)
    document.removeEventListener('mouseup', onUp)
  }
  document.addEventListener('mousemove', onMove)
  document.addEventListener('mouseup', onUp)
}

const selectedOrder = ref(null)
const orderDetailVisible = ref(false)
const selectedRecord = ref(null)
const recordDetailVisible = ref(false)

function showOrderDetail(order) {
  selectedOrder.value = order
  orderDetailVisible.value = true
}

function showRecordDetail(record) {
  selectedRecord.value = record
  recordDetailVisible.value = true
}

function toggleChat() {
  chatVisible.value = !chatVisible.value
  if (chatVisible.value) {
    chatFlex.value = '1.4 1 0'
    recordFlex.value = '1 1 0'
    if (!recordVisible.value) recordVisible.value = true
  } else {
    chatFlex.value = '0 1 0'
  }
}
function toggleRecord() {
  recordVisible.value = !recordVisible.value
  if (recordVisible.value) {
    recordFlex.value = '1 1 0'
    chatFlex.value = '1.4 1 0'
    if (!chatVisible.value) chatVisible.value = true
  } else {
    recordFlex.value = '0 1 0'
  }
}

// ═══ 问诊聊天 + AI 生成 ═══
const generating = ref(false)
const { create: createRecord, getByPatient, syncFromApi } = useMedicalRecord()

const localMessages = ref([])
// 段落级流式说话人分类状态：AOSC 缓存 + 分类中 id 集合
// 借用 Streaming Sortformer 的到达顺序缓存思路：每段 ASR 提交后立即触发一次分类，
// 仅当段本身还未被医生手动打标时才写入；context 携带最近 3 段助 LLM 判断。
const classifyingIds = ref(new Set())
const speakerSummary = computed(() => {
  let doctor = 0, patient = 0, unknown = 0
  for (const m of localMessages.value) {
    if (m.speaker === 'doctor') doctor++
    else if (m.speaker === 'patient') patient++
    else unknown++
  }
  return { doctor, patient, unknown }
})
const detailExpanded = ref(false) // 患者详情默认折叠
const toastMsg = ref('')
const toastVisible = ref(false)
const toastType = ref('info')

const patientRecords = computed(() =>
  currentPatient.value ? getByPatient(currentPatient.value.patientId) : []
)

function showToast(msg, type = 'info') {
  toastMsg.value = msg
  toastType.value = type
  toastVisible.value = true
  const duration = type === 'success' ? 5000 : 3000
  setTimeout(() => { toastVisible.value = false }, duration)
}

function onSendMessage(text) {
  const id = 'msg-local-' + Date.now() + '-' + Math.random().toString(36).slice(2, 6)
  localMessages.value.push({
    id,
    text,
    ts: new Date().toISOString(),
    speaker: null,
  })
  classifyNewSegment(id).catch(() => { /* 静默降级：分类失败时段落保持 speaker=null，医生可手动指定 */ })
}

async function classifyNewSegment(msgId) {
  const targetIdx = localMessages.value.findIndex(m => m.id === msgId)
  if (targetIdx < 0) return
  if (localMessages.value[targetIdx].speaker) return
  classifyingIds.value.add(msgId)
  try {
    // 带最近 3 段上下文送 LLM，帮它区分角色
    const contextStart = Math.max(0, targetIdx - 3)
    const segments = localMessages.value.slice(contextStart, targetIdx + 1).map((m, i) => ({
      seq: contextStart + i + 1,
      text: m.text,
    }))
    const result = await attributeSegments({ segments })
    const targetSeq = targetIdx + 1
    const attr = result?.attributions?.find(a => a.seq === targetSeq)
    if (attr && attr.speaker) {
      const cur = localMessages.value.find(m => m.id === msgId)
      if (cur && !cur.speaker) cur.speaker = attr.speaker
    }
  } finally {
    classifyingIds.value.delete(msgId)
  }
}

function onEditMessage({ id, text }) {
  const msg = localMessages.value.find(m => m.id === id)
  if (msg) msg.text = text
}

function onDeleteMessage(id) {
  localMessages.value = localMessages.value.filter(m => m.id !== id)
}

function onFlipSpeaker(id) {
  const msg = localMessages.value.find(m => m.id === id)
  if (!msg) return
  msg.speaker = msg.speaker === 'doctor' ? 'patient' : 'doctor'
}

async function onGenerate() {
  if (!currentPatient.value) return
  generating.value = true
  try {
    // 1. 先做说话人分类（如果有段落）
    if (localMessages.value.length > 0) {
      try {
        const attr = await attributeSegments({
          segments: localMessages.value.map((m, i) => ({ seq: i + 1, text: m.text })),
        })
        // 用 LLM 返回的 speaker 更新 localMessages（保留医生手工纠正过的段落）
        for (const a of (attr?.attributions || [])) {
          const target = localMessages.value[a.seq - 1]
          if (target && !target.speaker) target.speaker = a.speaker
        }
      } catch {
        /* 分类失败不阻塞病历生成，段落保持 speaker=null */
      }
    }
    // 2. 保存问诊记录获取 consultationId
    const convText = localMessages.value.map(m => m.text).join('；')
    const consultationResp = await saveConsultation({
      registrationId: currentPatient.value.registrationId,
      patientId: currentPatient.value.patientId,
      chiefComplaint: recordForm.value.chiefComplaint || convText.slice(0, 100),
      presentIllness: recordForm.value.presentHistory || convText,
      pastHistory: recordForm.value.pastHistory || '',
      physicalExam: recordForm.value.physicalExam || '',
      initialDiagnosis: recordForm.value.diagnosis || '',
    })
    // 3. 组装带时间戳 + speaker 标签的逐句转写
    const transcriptSegments = localMessages.value
      .map(m => {
        const t = m.ts ? new Date(m.ts) : null
        const stamp = t ? `[${String(t.getHours()).padStart(2, '0')}:${String(t.getMinutes()).padStart(2, '0')}:${String(t.getSeconds()).padStart(2, '0')}]` : ''
        const role = m.speaker === 'doctor' ? '医生：' : m.speaker === 'patient' ? '患者：' : ''
        return `${stamp} ${role}${m.text}`.trim()
      })
      .join('\n')
    // 4. 调用 AI 生成病历草稿（带说话人标签）
    const result = await generateMedicalRecord({
      consultationId: consultationResp.consultationId,
      registrationId: currentPatient.value.registrationId,
      patientId: currentPatient.value.patientId,
      transcriptSegments: transcriptSegments || undefined,
    })
    if (result) {
      recordForm.value = {
        chiefComplaint: result.chiefComplaint || '',
        presentHistory: result.presentIllness || '',
        pastHistory: result.pastHistory || '',
        physicalExam: result.physicalExam || '',
        diagnosis: result.diagnosis || '',
      }
      recordBaseline.value = { ...recordForm.value }
      recordErrors.value = []
    }
  } catch (e) {
    showToast(e.message || 'AI 生成失败，请重试', 'danger')
  } finally {
    generating.value = false
  }
}

function formatDate(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

// ═══ 病历草稿表单（内嵌在右栏，AI 填充驱动） ═══
const recordForm = ref(createEmptyRecord())
const recordErrors = ref([])
const recordBaseline = ref(createEmptyRecord())

function createEmptyRecord() {
  return {
    chiefComplaint: '',
    presentHistory: '',
    pastHistory: '',
    physicalExam: '',
    diagnosis: '',
  }
}

const hasRecordChanges = computed(() => {
  if (!recordForm.value || !recordBaseline.value) return false
  return Object.keys(recordBaseline.value).some(k =>
    (recordForm.value[k] || '') !== (recordBaseline.value[k] || '')
  )
})
const currentRecordSaved = computed(() => {
  if (!currentPatient.value || !recordBaseline.value) return false
  return !hasRecordChanges.value && Object.values(recordBaseline.value).some(v => v)
})

function isRecordInvalid(field) {
  return recordErrors.value.some(e => e.startsWith(recordFieldLabel(field)))
}

function recordFieldLabel(field) {
  return { chiefComplaint: '主诉', presentHistory: '现病史', diagnosis: '初步诊断' }[field] || field
}

function validateRecord() {
  const errors = []
  if (!recordForm.value.chiefComplaint.trim()) errors.push('主诉 必填')
  if (!recordForm.value.presentHistory.trim()) errors.push('现病史 必填')
  if (!recordForm.value.diagnosis.trim()) errors.push('初步诊断 必填')
  recordErrors.value = errors
  return errors.length === 0
}

async function onSaveRecord() {
  if (!validateRecord() || !currentPatient.value) return
  try {
    // 1. 先保存问诊记录，获取 consultationId
    const consultationResp = await saveConsultation({
      registrationId: currentPatient.value.registrationId,
      patientId: currentPatient.value.patientId,
      chiefComplaint: recordForm.value.chiefComplaint,
      presentIllness: recordForm.value.presentHistory,
      pastHistory: recordForm.value.pastHistory,
      physicalExam: recordForm.value.physicalExam,
      initialDiagnosis: recordForm.value.diagnosis,
    })
    // 2. 再用 consultationId 保存病历
    await saveMedicalRecord({
      consultationId: consultationResp.consultationId,
      registrationId: currentPatient.value.registrationId,
      patientId: currentPatient.value.patientId,
      chiefComplaint: recordForm.value.chiefComplaint,
      presentIllness: recordForm.value.presentHistory,
      pastHistory: recordForm.value.pastHistory,
      physicalExam: recordForm.value.physicalExam,
      diagnosis: recordForm.value.diagnosis,
      treatmentAdvice: '',
      aiGenerated: false,
    })
    // 同时写入本地缓存以便 computed 立即反映
    createRecord({
      patientId: currentPatient.value.patientId,
      registrationId: currentPatient.value.registrationId,
      fields: { ...recordForm.value },
    })
    recordBaseline.value = { ...recordForm.value }
    showToast(`病历已保存`, 'success')
  } catch {
    showToast('保存病历失败', 'danger')
  }
}

function onRecordReset() {
  if (hasRecordChanges.value && !confirm('放弃当前草稿修改？')) return
  if (recordBaseline.value) {
    recordForm.value = { ...recordBaseline.value }
  } else {
    recordForm.value = createEmptyRecord()
  }
  recordErrors.value = []
}

// 监听选中患者变化
watch(selectedId, async (newId) => {
  if (newId) {
    const p = patients.value.find(q => q.id === newId)
    const pid = p?.patientId ?? Number(newId)
    await Promise.all([
      syncFromApi(pid),
      loadPatientOrders(pid, newId),
    ])
  } else {
    patientOrders.value = []
  }
  const p = newId ? patients.value.find(q => q.id === newId) : null
  const pid = p?.patientId ?? null
  const regId = p?.registrationId ?? null
  if (pid && draftCache.value[pid]) {
    localMessages.value = [...draftCache.value[pid]]
  } else if (pid) {
    localMessages.value = getInitialMessages(pid, regId)
  } else {
    localMessages.value = []
  }
  generating.value = false
  detailExpanded.value = false
  // 切换患者时重置草稿和已选
  if (newId) {
    const p = patients.value.find(q => q.id === newId)
    const pid = p?.patientId ?? null
    // 尝试加载本次就诊已保存的病历
    const rec = pid ? getByPatient(pid).find(r => r.registrationId === newId) : null
    if (rec) {
      recordForm.value = {
        chiefComplaint: rec.fields.chiefComplaint || '',
        presentHistory: rec.fields.presentHistory || '',
        pastHistory: rec.fields.pastHistory || '',
        physicalExam: rec.fields.physicalExam || '',
        diagnosis: rec.fields.diagnosis || '',
      }
    } else {
      recordForm.value = createEmptyRecord()
    }
    recordBaseline.value = { ...recordForm.value }
    recordErrors.value = []
    selectedOrders.value = []
    orderNotes.value = ''
    aiRxDraft.value = []
    drugs.value = [{ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服' }]
  }
}, { immediate: true })

// ═══ 问诊对话：自动保存到 localStorage ═══
let saveTimer = null
watch(localMessages, (msgs) => {
  const p = selectedId.value ? patients.value.find(q => q.id === selectedId.value) : null
  const pid = p?.patientId ?? null
  const regId = p?.registrationId ?? null
  if (pid == null || regId == null) return
  if (saveTimer) clearTimeout(saveTimer)
  saveTimer = setTimeout(() => saveMessages(pid, regId, msgs), 300)
}, { deep: true })

// ═══ 开单（抽屉） ═══
const orderDrawerOpen = ref(false)
const orderType = ref('exam')
const orderSearch = ref('')
const selectedOrders = ref([])
const orderNotes = ref('')

// 来自 API 的检查/检验项目
const examItems = ref([])
const labItems = ref([])

const totalExamItems = computed(() => examItems.value.length)
const totalLabItems = computed(() => labItems.value.length)

// 已开单项目按类型（exam/lab）归集为名字集合 —— 用于禁用重复开单
// 后端订单接口只返回 itemName（不返回 itemId），所以按归一化名字比对
function normalizeItemName(s) {
  return String(s || '').replace(/\s+/g, '').toLowerCase()
}
const orderedItemNamesByType = computed(() => {
  const exam = new Set()
  const lab = new Set()
  for (const o of patientOrders.value) {
    const key = normalizeItemName(o.itemName)
    if (!key) continue
    if (o.type === 'exam') exam.add(key)
    else if (o.type === 'lab') lab.add(key)
  }
  return { exam, lab }
})
function isItemAlreadyOrdered(item) {
  const set = orderType.value === 'exam'
    ? orderedItemNamesByType.value.exam
    : orderedItemNamesByType.value.lab
  return set.has(normalizeItemName(item?.name))
}

// 根据 API 数据动态分组（按 category / sampleType）
const examGroups = computed(() => {
  const groups = {}
  examItems.value.forEach(item => {
    const cat = item.category || 'other'
    if (!groups[cat]) groups[cat] = []
    groups[cat].push({ id: item.itemId, name: item.name || item.itemName, dept: '', group: cat })
  })
  return Object.entries(groups).map(([key, items]) => ({
    key: key.replace(/\s+/g, '-'),
    label: key,
    items,
  }))
})

const labGroups = computed(() => {
  const groups = {}
  labItems.value.forEach(item => {
    const cat = item.sampleType || '其他'
    if (!groups[cat]) groups[cat] = []
    groups[cat].push({ id: item.itemId, name: item.name || item.itemName, dept: '', group: cat })
  })
  return Object.entries(groups).map(([key, items]) => ({
    key: key.replace(/\s+/g, '-'),
    label: key,
    items,
  }))
})

const filteredOrderGroups = computed(() => {
  const groups = orderType.value === 'exam' ? examGroups.value : labGroups.value
  if (!orderSearch.value) return groups
  const q = orderSearch.value.toLowerCase()
  return groups.map(g => ({
    ...g,
    items: g.items.filter(i => i.name.toLowerCase().includes(q) || String(i.id).includes(q)),
  })).filter(g => g.items.length > 0)
})

const allOrderItems = computed(() => {
  const map = {}
  examItems.value.forEach(i => { map[i.itemId] = i.name || i.itemName })
  labItems.value.forEach(i => { map[i.itemId] = i.name || i.itemName })
  return map
})
function getItemName(id) { return allOrderItems.value[id] || String(id) }

function openOrderDrawer() { orderDrawerOpen.value = true; rxDrawerOpen.value = false }
function closeOrderDrawer() { orderDrawerOpen.value = false }

async function submitOrders() {
  if (!currentPatient.value || selectedOrders.value.length === 0) return
  try {
    if (orderType.value === 'exam') {
      await createExamOrder({
        registrationId: currentPatient.value.registrationId,
        patientId: currentPatient.value.patientId,
        itemIds: selectedOrders.value,
        clinicalDiagnosis: currentPatient.value.complaint || '',
        purpose: orderNotes.value,
      })
    } else {
      await createLabOrder({
        registrationId: currentPatient.value.registrationId,
        patientId: currentPatient.value.patientId,
        itemIds: selectedOrders.value,
        clinicalDiagnosis: currentPatient.value.complaint || '',
        purpose: orderNotes.value,
      })
    }
    selectedOrders.value = []
    orderNotes.value = ''
    orderSearch.value = ''
    orderDrawerOpen.value = false
    showToast('检查/检验单已开具', 'success')
    // 刷新当前患者的订单列表
    await loadPatientOrders(currentPatient.value.patientId, currentPatient.value.registrationId)
  } catch {
    showToast('开单失败，请重试', 'danger')
  }
}

// ═══ 处方（抽屉） ═══
const rxDrawerOpen = ref(false)
const drugs = ref([{ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服' }])
const submittingRx = ref(false)
const showAiModal = ref(false)
const aiRxGenerating = ref(false)
const aiRxDraft = ref([])

// AI 处方审核
const auditStatus = ref('idle') // idle | pending | complete | error
const auditResult = ref(null)
const auditRiskClass = computed(() => {
  const level = auditResult.value?.riskLevel || ''
  if (level.includes('高')) return 'high'
  if (level.includes('中')) return 'medium'
  return 'low'
})
const canSubmitAudit = computed(() => auditStatus.value === 'complete' && auditResult.value?.allowSubmit === true)
const submitBtnTitle = computed(() => {
  if (!auditResult.value) return '请先点击"AI 处方审核"进行审核'
  if (!auditResult.value.allowSubmit) return 'AI 审核未通过，请调整处方后重新审核'
  return '提交处方'
})

function auditPrescription() {
  const p = currentPatient.value
  if (!p) { showToast('请选择患者', 'warning'); return }
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToast('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }
  auditStatus.value = 'pending'
  auditResult.value = null
  showToast('AI 处方审核已提交，审核完成后将通知您', 'info')
  checkPrescription({
    registrationId: p.registrationId,
    patientId: p.patientId,
    diagnosis: p.complaint || p.chiefComplaint || '',
    items: drugs.value.map(d => ({
      drugName: d.name,
      specification: d.spec,
      dosage: d.dosage,
      frequency: d.frequency,
      usageMethod: d.route,
      quantity: '1',
    })),
  }).then(result => {
    auditResult.value = result
    auditStatus.value = 'complete'
    if (!result.allowSubmit) {
      showToast('AI 审核未通过，请调整处方后重新审核', 'warning')
    } else {
      showToast('AI 处方审核完成，可提交处方', 'success')
    }
  }).catch(e => {
    auditStatus.value = 'error'
    showToast('AI 处方审核失败: ' + (e.message || '未知错误'), 'warning')
  })
}

function dismissAudit() {
  auditResult.value = null
  auditStatus.value = 'idle'
}

const rxExistingPrescription = ref(null)
const rxReadonly = computed(() => !!rxExistingPrescription.value)

async function openRxDrawer() {
  rxDrawerOpen.value = true; orderDrawerOpen.value = false
  rxExistingPrescription.value = null
  if (!currentPatient.value) return
  try {
    const { fetchDoctorPrescriptionByRegistration } = await import('@/api/client')
    const existing = await fetchDoctorPrescriptionByRegistration(currentPatient.value.registrationId)
    if (existing && existing.items?.length) {
      rxExistingPrescription.value = existing
      drugs.value = existing.items.map(item => ({
        name: item.drugName, spec: item.specification, dosage: item.dosage,
        frequency: item.frequency, route: item.usageMethod,
      }))
    }
  } catch { /* 无处方 */ }
}
function closeRxDrawer() { rxDrawerOpen.value = false }

function addDrug() {
  drugs.value.push({ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服' })
}
function removeDrug(idx) {
  if (drugs.value.length > 1) drugs.value.splice(idx, 1)
}
function savePrescriptionDraft() { showToast('处方已暂存', 'info') }

async function generateAiPrescription() {
  const p = currentPatient.value
  if (!p) return
  aiRxGenerating.value = true
  try {
    const result = await generatePrescription({
      registrationId: p.registrationId,
      patientId: p.patientId,
      chiefComplaint: p.complaint || '',
      presentIllness: '',
      initialDiagnosis: p.complaint || '',
    })
    const items = (result?.items || []).map(it => ({
      name: it.drugName,
      spec: it.specification,
      dosage: it.dosage,
      frequency: it.frequency,
      route: it.usageMethod,
      reason: it.reason || '',
      accepted: false,
      rejected: false,
    }))
    aiRxDraft.value = items
    if (items.length === 0) {
      showToast(result?.reasoning || 'AI 暂无建议，请手动开方', 'info')
    }
  } catch (e) {
    showToast(e.message || '生成失败', 'warning')
  } finally {
    aiRxGenerating.value = false
  }
}

function acceptAiRx(idx) { aiRxDraft.value[idx].accepted = true; drugs.value.push({ ...aiRxDraft.value[idx] }) }
function rejectAiRx(idx) { aiRxDraft.value[idx].rejected = true }
function acceptAllAiRx() {
  aiRxDraft.value.forEach((d) => { if (!d.accepted && !d.rejected) { d.accepted = true; drugs.value.push({ ...d }) } })
}
function rejectAllAiRx() {
  aiRxDraft.value.forEach(d => { d.accepted = false; d.rejected = true })
}

async function submitPrescription() {
  const p = currentPatient.value
  if (!p) return
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToast('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }
  submittingRx.value = true
  showAiModal.value = true
  try {
    await createPrescription({
      registrationId: p.registrationId,
      patientId: p.patientId,
      diagnosis: p.complaint || '',
      riskLevel: auditResult.value?.riskLevel || '低风险',
      reviewResult: auditResult.value?.reviewResult || '审核通过',
      reviewSuggestion: auditResult.value?.reviewSuggestion || '',
      allowSubmit: auditResult.value?.allowSubmit !== false,
      items: drugs.value.map(d => ({
        drugName: d.name,
        specification: d.spec,
        dosage: d.dosage,
        frequency: d.frequency,
        usageMethod: d.route,
        quantity: '1',
      })),
    })
    showAiModal.value = false
    rxDrawerOpen.value = false
    showToast('处方已提交', 'success')
  } catch {
    showAiModal.value = false
    showToast('处方提交失败', 'danger')
  } finally {
    submittingRx.value = false
  }
}

// ═══ 完成就诊 ═══
const visitConfirmed = ref(false)
async function confirmVisit() {
  if (!confirm('确认完成本次就诊？') || !currentPatient.value) return
  try {
    await completeDoctorVisit(currentPatient.value.registrationId)
    visitConfirmed.value = true
    showToast('就诊已完成', 'success')
    // 留在当前页面，不需要跳转
  } catch {
    showToast('完成就诊失败', 'danger')
  }
}

onMounted(async () => {
  try {
    // 并发加载患者队列 + 检查/检验项目
    const [queue, exams, labs] = await Promise.all([
      fetchDoctorPatientQueue(),
      fetchExamItems(),
      fetchLabItems(),
    ])

    // 映射 API QueuePatient 到旧 Patient 形状以保持模板兼容
    patients.value = (queue || []).map(p => ({
      id: p.registrationId,
      registrationId: p.registrationId,
	      patientId: p.patientId,
      name: p.patientName,
      age: p.age,
      gender: p.gender,
      complaint: p.chiefComplaint,
      risk: p.riskLevel === '高风险' ? 'high' : p.riskLevel === '中风险' ? 'mid' : 'low',
      queNo: p.queueNo,
      status: p.status === 'PENDING' ? 'wait' : p.status === 'IN_PROGRESS' ? 'treating' : 'done',
      phone: '',
      allergy: '',
    }))

    examItems.value = exams || []
    labItems.value = labs || []

    const pid = Number(route.query.patientId)
    if (pid && patients.value.find(p => p.id === pid)) {
      selectedId.value = pid
    }
  } catch {
    patients.value = []
    examItems.value = []
    labItems.value = []
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
/* ═══ 布局：左栏队列（固定） + 右栏工作区（自适应） ═══ */
.workbench {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 16px;
  height: calc(100vh - var(--header-h) - 32px);
  min-height: 600px;
}
/* 响应式：窄屏时队列缩小 */
@media (max-width: 1100px) {
  .workbench { grid-template-columns: 240px 1fr; gap: 12px; }
}
@media (max-width: 720px) {
  .workbench { grid-template-columns: 1fr; height: auto; min-height: auto; }
  .queue-pane { max-height: 200px; }
}

/* ═══ 队列侧栏（独立滚动） ═══ */
.queue-pane {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-height: 0;
}
.queue-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 16px 20px 8px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}
.queue-header h3 { font: 600 14px/1 var(--font-display); margin: 0; }
.queue-count { font: 400 12px/1 var(--font-mono); color: var(--muted); }

.queue-filters { padding: 12px 16px; border-bottom: 1px solid var(--border); flex-shrink: 0; }
.search-wrap { position: relative; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.risk-filter { margin-top: 8px; }
.risk-filter-select { width: 100%; padding: 6px 10px; border: 1px solid var(--border); border-radius: 6px; font: 500 12px/1.3 var(--font-body); color: var(--fg); background: var(--surface); cursor: pointer; outline: none; appearance: none; -webkit-appearance: none; background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 16 16' xmlns='http://www.w3.org/2000/svg' fill='none' stroke='%236b7c7a' stroke-width='1.5'%3E%3Cpath d='M4 6l4 4 4-4'/%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: right 8px center; background-size: 12px 12px; padding-right: 26px; }
.risk-filter-select:focus { border-color: var(--accent); }

.queue-list { list-style: none; padding: 6px 0; margin: 0; flex: 1; overflow-y: auto; min-height: 0; }
.queue-item { display: flex; gap: 10px; padding: 10px 16px; cursor: pointer; border-left: 3px solid transparent; transition: background 0.12s; }
.queue-item:hover { background: var(--fg-soft); }
.queue-item.active { background: var(--accent-soft); border-left-color: var(--accent); }
.queue-item.risk-high.active { border-left-color: var(--danger); }
.queue-avatar { width: 34px; height: 34px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 13px/1 var(--font-display); flex-shrink: 0; }
.queue-avatar.risk-high { background: var(--danger-soft); color: var(--danger); }
.queue-avatar.risk-mid { background: var(--warning-soft); color: var(--warning); }
.queue-info { flex: 1; min-width: 0; }
.queue-name { display: flex; justify-content: space-between; align-items: baseline; gap: 6px; }
.queue-name span:first-child { font: 600 13px/1.3 var(--font-body); }
.queue-no { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.queue-detail { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.queue-meta { display: flex; gap: 6px; margin-top: 4px; align-items: center; }
.status-tag { padding: 1px 6px; border-radius: 999px; font: 500 10px/1.3 var(--font-body); }
.status-tag.wait { background: var(--warning-soft); color: var(--warning); }
.status-tag.treating { background: var(--info-soft); color: var(--info); }
.status-tag.done { background: var(--success-soft); color: var(--success); }
.draft-pill { padding: 1px 6px; border-radius: 999px; font: 500 10px/1.3 var(--font-body); background: var(--info-soft); color: var(--info); }

/* ═══ 工作区（右栏：聊天布局） ═══ */
.work-pane {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}
.state-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  text-align: center;
  color: var(--muted);
}
.state-empty h3 { font: 600 14px/1.3 var(--font-body); margin: 0; color: var(--fg); }
.state-empty p { font: 400 12px/1.4 var(--font-body); margin: 0; }

/* 顶部摘要栏 */
.summary-bar {
  display: flex;
  flex-direction: column;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
  background: var(--surface);
}
.summary-main {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
}
.summary-id { display: flex; align-items: center; gap: 12px; flex: 1; min-width: 0; }
.summary-avatar { width: 40px; height: 40px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 16px/1 var(--font-display); flex-shrink: 0; }
.summary-avatar.risk-high { background: var(--danger-soft); color: var(--danger); }
.summary-avatar.risk-mid { background: var(--warning-soft); color: var(--warning); }
.summary-avatar.risk-low { background: var(--success-soft); color: var(--success); }
.summary-text { flex: 1; min-width: 0; overflow: hidden; }
.summary-line1 { display: flex; align-items: center; gap: 8px; flex-wrap: nowrap; }
.summary-line1 h2 { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.summary-line1 h2 { font: 700 17px/1.2 var(--font-display); color: var(--fg); margin: 0; letter-spacing: -0.01em; }
.summary-line2 { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-top: 4px; font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.summary-complaint { color: var(--fg); font-weight: 500; }
.dot-sep { color: var(--border); }
.risk-pill { display: inline-flex; align-items: center; gap: 5px; padding: 3px 10px; border-radius: 999px; font: 600 11px/1.2 var(--font-mono); letter-spacing: 0.04em; }
.risk-pill.risk-high { background: var(--danger-soft); color: var(--danger); }
.risk-pill.risk-mid { background: var(--warning-soft); color: var(--warning); }
.risk-pill.risk-low { background: var(--success-soft); color: var(--success); }
.risk-dot { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.allergy-chip { display: inline-flex; align-items: center; gap: 3px; padding: 1px 8px; border-radius: 6px; font: 500 11px/1.3 var(--font-body); color: var(--danger); background: var(--danger-soft); }

/* 功能按钮组 */
.summary-actions { display: flex; align-items: center; gap: 6px; flex-shrink: 0; flex-wrap: wrap; }
.action-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--fg);
  border-radius: 8px;
  font: 500 12px/1.3 var(--font-body);
  cursor: pointer;
  transition: border-color 0.12s, background 0.12s, color 0.12s;
  white-space: nowrap;
}
.action-btn:hover { border-color: var(--accent); color: var(--accent); }
.action-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.action-btn.active { background: var(--accent-soft); border-color: var(--accent); color: var(--accent); }
.action-btn.primary { background: var(--accent); color: #fff; border-color: var(--accent); }
.action-btn.primary:hover { background: color-mix(in oklch, var(--accent) 88%, black); border-color: transparent; color: #fff; }
.action-badge {
  display: inline-grid;
  place-items: center;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--accent);
  color: #fff;
  font: 600 10px/1 var(--font-mono);
  margin-left: 2px;
}
.action-btn.primary .action-badge { background: rgba(255,255,255,0.3); }

/* 患者详情（渐进式披露） */
.detail-panel {
  border-top: 1px solid var(--border);
  padding: 14px 20px 18px;
  background: var(--bg);
  max-height: 360px;
  overflow-y: auto;
}
.ai-alert { display: flex; align-items: center; gap: 10px; padding: 10px 14px; background: var(--danger-soft); border-radius: var(--radius-md); margin-bottom: 14px; }
.ai-alert-label { font: 600 10px/1 var(--font-mono); color: var(--danger); letter-spacing: 0.04em; flex-shrink: 0; padding: 3px 8px; background: var(--surface); border: 1px solid color-mix(in oklch, var(--danger) 25%, transparent); border-radius: 999px; }
.ai-alert-text { font: 500 12px/1.5 var(--font-body); color: var(--fg); }
.detail-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 18px; }
.detail-col h6 { font: 500 10px/1 var(--font-mono); color: var(--muted); text-transform: uppercase; letter-spacing: 0.1em; margin: 0 0 8px; }
.detail-list { list-style: none; padding: 0; margin: 0; }
.detail-item { display: flex; align-items: center; gap: 8px; padding: 4px 0; font: 400 12px/1.4 var(--font-body); }
.detail-item.clickable { cursor: pointer; transition: background 0.1s; border-radius: 4px; padding: 4px 6px; margin: 0 -6px; }
.detail-item.clickable:hover { background: var(--accent-soft); }
.detail-item-name { flex: 1; color: var(--fg); min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail-item-date { font: 400 11px/1 var(--font-mono); color: var(--muted); flex-shrink: 0; }
.badge { padding: 2px 8px; border-radius: 999px; font: 500 10px/1.3 var(--font-mono); flex-shrink: 0; }
.badge-info { background: var(--info-soft); color: var(--info); }
.badge-accent { background: var(--accent-soft); color: var(--accent); }

/* ═══ 主工作区：对话 + 草稿（flex 布局） ═══ */
.workspace {
  flex: 1;
  display: flex;
  flex-direction: row;
  align-items: stretch;
  min-height: 0;
  overflow: hidden;
}
.ws-chat {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  padding: 14px 18px;
  flex: 1.4 1 0;
}
.ws-record {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
  background: var(--bg);
  overflow: hidden;
  flex: 1 1 0;
}

/* 可拖拽分隔线 */
.resize-handle {
  flex: 0 0 5px;
  cursor: col-resize;
  background: transparent;
  position: relative;
  z-index: 5;
}
.resize-handle:hover,
.resize-handle:active {
  background: var(--accent-soft);
}
.resize-handle.collapsed {
  cursor: e-resize;
}
.resize-handle.collapsed:hover {
  background: var(--accent);
  opacity: 0.5;
}
.resize-handle::after {
  content: "";
  position: absolute;
  left: 2px;
  top: 50%;
  transform: translateY(-50%);
  width: 1px;
  height: 32px;
  background: var(--border);
  border-radius: 1px;
}

/* 病历草稿头部控制 */
.record-header-left {
  display: flex;
  align-items: center;
  gap: 6px;
}
.collapse-record-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border: 0;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  border-radius: 4px;
  padding: 0;
}
.collapse-record-btn:hover {
  background: var(--fg-soft);
  color: var(--fg);
}

/* 更多操作下拉菜单 */
.more-wrap { position: relative; }
.more-btn { padding: 6px 8px !important; }
.more-dropdown {
  position: absolute;
  right: 0;
  top: calc(100% + 4px);
  z-index: 100;
  min-width: 180px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: 0 8px 24px rgba(0,0,0,0.12);
  padding: 4px;
}
.more-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 12px;
  border: 0;
  background: transparent;
  color: var(--fg);
  font: 400 13px/1.4 var(--font-body);
  cursor: pointer;
  border-radius: 6px;
  text-align: left;
  transition: background 0.1s;
}
.more-item:hover { background: var(--fg-soft); }
.more-item svg { flex-shrink: 0; color: var(--muted); }
.more-status { margin-left: auto; font: 400 11px/1 var(--font-mono); color: var(--muted); }
.more-status.on { color: var(--accent); }
.more-badge { margin-left: auto; padding: 1px 6px; border-radius: 999px; font: 500 10px/1.3 var(--font-mono); background: var(--accent-soft); color: var(--accent); }
.more-badge.warn { background: var(--warning-soft); color: var(--warning); }

/* 响应式：因按钮已收进菜单，header 始终单行 */
.action-btn-text { display: inline; }
@media (max-width: 800px) {
  .summary-complaint { display: none; }
  .summary-avatar { display: none; }
  .summary-main { padding: 8px 12px; gap: 8px; }
}
@media (max-width: 500px) {
  .summary-line2 .dot-sep, .summary-line2 span:first-child { display: none; }
  .risk-pill { font-size: 10px; padding: 2px 6px; }
}
.record-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  padding: 12px 18px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}
.record-header h4 { font: 600 13px/1.3 var(--font-display); margin: 0; }
.record-tools { display: flex; align-items: center; gap: 8px; }
.record-status { font: 500 10px/1 var(--font-mono); padding: 3px 8px; border-radius: 999px; }
.record-status.unsaved { background: var(--warning-soft); color: var(--warning); }
.record-status.saved { background: var(--success-soft); color: var(--success); }
.record-status.loading { background: var(--accent-soft); color: var(--accent); }

.record-empty {
  flex: 1;
  padding: 40px 24px;
  text-align: center;
  color: var(--muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
}
.record-empty p { margin: 0; font: 400 12px/1.5 var(--font-body); }
.record-empty-hint { color: var(--border); font-size: 11px !important; }

.record-loading {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 40px 24px;
  color: var(--muted);
}
.record-loading .loading-title { font: 600 13px/1.3 var(--font-body); margin: 8px 0 0; color: var(--fg); }
.record-loading .loading-hint { font: 400 11px/1.4 var(--font-body); margin: 0; }

.record-form {
  flex: 1;
  overflow-y: auto;
  padding: 14px 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
}
.field-group { display: flex; flex-direction: column; gap: 4px; }
.field-group label { font: 500 12px/1.3 var(--font-body); color: var(--fg); }
.field-group label.required::after { content: ' *'; color: var(--danger); }
.field-group textarea {
  padding: 7px 10px;
  border: 1px solid var(--border);
  border-radius: 8px;
  font: 13px/1.5 var(--font-body);
  outline: none;
  background: var(--surface);
  resize: vertical;
  font-family: var(--font-body);
}
.field-group textarea:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.field-group textarea[aria-invalid="true"] { border-color: var(--danger); box-shadow: 0 0 0 3px var(--danger-soft); }

.record-footer {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 10px;
  border-top: 1px solid var(--border);
  margin-top: 4px;
}
.record-footer .draft-hint { font: 400 11px/1 var(--font-body); color: var(--muted); margin-right: auto; }

.alert-danger {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  font: 400 12px/1.5 var(--font-body);
  background: var(--danger-soft);
  color: var(--danger);
  border: 1px solid color-mix(in oklch, var(--danger) 18%, transparent);
}
.form-row { display: flex; flex-direction: column; gap: 4px; }
.form-row.two-col, .form-row.three-col { display: grid; gap: 12px; }
.form-row.two-col { grid-template-columns: 1fr 1fr; }
.form-row.three-col { grid-template-columns: 1fr 1fr 1fr; }
.form-row label, label.required { font: 500 12px/1.3 var(--font-body); color: var(--fg); }
.form-row input, .form-row textarea, .form-row select { padding: 7px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--surface); resize: vertical; }
.form-row input:focus, .form-row textarea:focus, .form-row select:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 8px 0; text-align: center; }
.muted { color: var(--muted); }

/* 按钮 */
.btn { display: inline-flex; align-items: center; justify-content: center; gap: 6px; padding: 7px 14px; border-radius: 8px; font: 500 12px/1.3 var(--font-body); cursor: pointer; transition: background 0.12s, border-color 0.12s, color 0.12s; border: 1px solid transparent; }
.btn:disabled { opacity: 0.5; cursor: not-allowed; }
.btn-primary { background: var(--accent); color: #fff; border-color: var(--accent); }
.btn-primary:hover:not(:disabled) { background: color-mix(in oklch, var(--accent) 88%, black); }
.btn-secondary { background: var(--surface); color: var(--fg); border-color: var(--border); }
.btn-secondary:hover:not(:disabled) { border-color: var(--muted); }
.btn-ghost { background: transparent; color: var(--muted); }
.btn-ghost:hover:not(:disabled) { background: var(--fg-soft); color: var(--fg); }
.btn-sm { padding: 5px 10px; font-size: 11px; }

/* ═══ 抽屉（开单/处方） ═══ */
.drawer-mask {
  position: fixed;
  inset: 0;
  background: rgba(0,0,0,0.32);
  z-index: 900;
  display: flex;
  justify-content: flex-end;
}
.drawer {
  width: 560px;
  max-width: 90vw;
  height: 100%;
  background: var(--surface);
  display: flex;
  flex-direction: column;
  box-shadow: -8px 0 32px rgba(0,0,0,0.12);
}
.drawer-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}
.drawer-header h3 { font: 600 15px/1.3 var(--font-display); margin: 0; }
.drawer-close { width: 28px; height: 28px; border: 0; background: transparent; cursor: pointer; font-size: 20px; color: var(--muted); border-radius: 6px; }
.drawer-close:hover { background: var(--fg-soft); color: var(--fg); }
.drawer-body { flex: 1; overflow-y: auto; padding: 18px 20px; min-height: 0; }
.drawer-footer { border-top: 1px solid var(--border); padding: 12px 20px; flex-shrink: 0; background: var(--bg); }
.drawer-actions { display: flex; gap: 8px; justify-content: flex-end; align-items: flex-end; flex-wrap: wrap; }
.drawer-actions .form-row { flex: 1; min-width: 180px; }
.drawer-actions .muted { margin-right: auto; }

/* 开单内容 */
.order-type-tabs { display: flex; gap: 8px; margin-bottom: 12px; }
.order-type-btn { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 12px 16px; border: 1px solid var(--border); border-radius: var(--radius-md); background: var(--surface); cursor: pointer; transition: all 0.15s; }
.order-type-btn:hover { border-color: var(--accent); }
.order-type-btn.active { border-color: var(--accent); background: var(--accent-soft); }
.order-type-name { font: 600 13px/1.3 var(--font-display); color: var(--fg); }
.order-type-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.order-search { position: relative; margin-bottom: 12px; }
.order-search .search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.order-search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.order-search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.order-groups { display: flex; flex-direction: column; gap: 14px; }
.order-group h5 { font: 500 12px/1 var(--font-body); margin: 0 0 6px; padding-bottom: 4px; border-bottom: 1px solid var(--border); }
.order-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 6px; }
.order-checkbox { display: flex; align-items: center; gap: 6px; padding: 5px 8px; border: 1px solid var(--border); border-radius: 6px; font: 400 12px/1.3 var(--font-body); cursor: pointer; }
.order-checkbox:has(input:checked) { background: var(--accent-soft); border-color: var(--accent); }
.order-checkbox input { margin: 0; }
.order-checkbox.is-ordered { cursor: not-allowed; opacity: 0.55; background: var(--fg-soft); border-style: dashed; }
.order-checkbox.is-ordered:has(input:checked) { background: var(--fg-soft); border-color: var(--border); }
.order-checkbox.is-ordered input { cursor: not-allowed; }
.order-checkbox.is-ordered span:first-of-type { text-decoration: line-through; color: var(--muted); }
.already-ordered-tag { margin-left: auto; padding: 1px 6px; border-radius: 999px; font: 500 10px/1.3 var(--font-mono); background: var(--muted-soft, color-mix(in oklch, var(--muted, #6b7c7a) 15%, transparent)); color: var(--muted); flex-shrink: 0; }
.selected-list { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-bottom: 10px; }
.selected-label { font: 400 11px/1.3 var(--font-mono); color: var(--muted); white-space: nowrap; }
.selected-chip { display: inline-flex; align-items: center; gap: 3px; padding: 1px 8px; background: var(--accent-soft); color: var(--accent); border-radius: 999px; font: 500 11px/1.3 var(--font-body); cursor: pointer; }
.selected-chip:hover { background: var(--danger-soft); color: var(--danger); }
.chip-remove { font-size: 14px; line-height: 1; opacity: 0.6; }

/* 处方内容 */
.rx-ai-bar { display: flex; align-items: center; gap: 12px; padding: 10px 14px; background: var(--accent-bg); border: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); border-radius: var(--radius-md); margin-bottom: 14px; }
.rx-ai-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.rx-review-panel { background: var(--surface); border: 1px solid var(--accent); border-radius: var(--radius-md); overflow: hidden; margin-bottom: 14px; }
.rx-review-header { display: flex; justify-content: space-between; align-items: center; padding: 10px 14px; background: var(--accent-soft); border-bottom: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); }
.rx-review-header h5 { font: 600 13px/1.3 var(--font-display); margin: 0; }
.rx-review-actions { display: flex; gap: 6px; }
.rx-review-item { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 10px 14px; border-bottom: 1px solid var(--border); transition: background 0.15s; }
.rx-review-item:last-child { border-bottom: 0; }
.rx-review-item.accepted { background: var(--success-soft); }
.rx-review-item.rejected { background: var(--fg-soft); opacity: 0.6; }
.rx-review-main { flex: 1; min-width: 0; }
.rx-review-name { font: 600 13px/1.3 var(--font-body); }
.rx-review-spec { font-weight: 400; color: var(--muted); margin-left: 6px; }
.rx-review-meta { font: 400 12px/1.3 var(--font-body); color: var(--muted); margin-top: 3px; }
.rx-review-reason { font: 400 11px/1.4 var(--font-body); color: var(--accent); margin-top: 4px; padding: 4px 8px; background: var(--accent-soft); border-radius: 4px; }
.rx-review-btns { display: flex; gap: 6px; align-items: center; flex-shrink: 0; }
.rx-status { font: 500 11px/1 var(--font-mono); padding: 3px 8px; border-radius: 999px; }
.rx-status.accepted { background: var(--success-soft); color: var(--success); }
.rx-status.rejected { background: var(--fg-soft); color: var(--muted); }

/* 紧凑型药品条目 */
.drug-entry { background: var(--bg); border: 1px solid var(--border); border-radius: 8px; padding: 10px 12px; margin-bottom: 8px; }
.drug-entry.readonly { opacity: 0.65; background: var(--fg-soft); }
.drug-entry.readonly input, .drug-entry.readonly select { background: var(--surface); cursor: not-allowed; }
.de-row-1, .de-row-2 { display: flex; gap: 8px; align-items: center; }
.de-row-2 { margin-top: 6px; }
.de-name { flex: 2; padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; font: 13px/1.4 var(--font-body); outline: none; background: var(--surface); }
.de-name:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.de-spec { flex: 1; padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; font: 13px/1.4 var(--font-body); outline: none; background: var(--surface); }
.de-spec:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.de-del { width: 26px; height: 26px; border: 0; background: transparent; color: var(--muted); cursor: pointer; border-radius: 4px; font-size: 16px; display: grid; place-items: center; flex-shrink: 0; }
.de-del:hover { background: var(--danger-soft); color: var(--danger); }
.de-dosage { flex: 1; padding: 5px 8px; border: 1px solid var(--border); border-radius: 6px; font: 12px/1.3 var(--font-body); outline: none; background: var(--surface); }
.de-freq, .de-route { flex: 1; padding: 5px 6px; border: 1px solid var(--border); border-radius: 6px; font: 12px/1.3 var(--font-body); background: var(--surface); outline: none; cursor: pointer; }
.de-dosage:focus, .de-freq:focus, .de-route:focus { border-color: var(--accent); }
.add-drug-btn { width: 100%; padding: 7px; border: 1px dashed var(--border); border-radius: 6px; background: transparent; color: var(--muted); font: 400 12px/1 var(--font-body); cursor: pointer; transition: border-color 0.15s, color 0.15s; }
.add-drug-btn:hover { border-color: var(--accent); color: var(--accent); }

.rx-readonly-banner { display: flex; align-items: center; gap: 6px; padding: 10px 14px; margin-bottom: 12px; background: var(--accent-soft); border: 1px solid var(--accent); border-radius: 8px; font: 500 12px/1.4 var(--font-body); color: var(--accent); }
.rx-readonly-banner svg { flex-shrink: 0; }
.rx-readonly-tip { font: 400 12px/1 var(--font-body); color: var(--muted); padding: 8px 0; text-align: center; }
.drug-remove { position: absolute; top: 6px; right: 6px; width: 22px; height: 22px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 50%; font-size: 16px; }
.drug-remove:hover { background: var(--danger-soft); color: var(--danger); }
.add-drug { margin-top: 4px; }

/* AI 审核结果面板 */
.audit-panel { background: var(--surface); border: 2px solid var(--border); border-radius: var(--radius-md); overflow: hidden; margin-bottom: 14px; }
.audit-panel.audit-high { border-color: var(--danger); }
.audit-panel.audit-medium { border-color: var(--warn); }
.audit-panel.audit-low { border-color: var(--success); }
.audit-header { display: flex; align-items: center; gap: 8px; padding: 10px 14px; background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-badge { padding: 2px 8px; border-radius: 999px; font: 600 11px/1 var(--font-mono); }
.audit-panel.audit-high .audit-badge { background: var(--danger-soft); color: var(--danger); }
.audit-panel.audit-medium .audit-badge { background: var(--warn-soft); color: var(--warn); }
.audit-panel.audit-low .audit-badge { background: var(--success-soft); color: var(--success); }
.audit-verdict { font: 600 13px/1 var(--font-body); flex: 1; }
.audit-close { width: 22px; height: 22px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 4px; font-size: 16px; display: grid; place-items: center; }
.audit-close:hover { background: var(--fg-soft); color: var(--fg); }
.audit-suggestion { padding: 8px 14px; font: 400 12px/1.5 var(--font-body); color: var(--fg); background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-section { padding: 8px 14px; border-bottom: 1px solid var(--border); }
.audit-section-title { font: 600 11px/1 var(--font-body); margin: 0 0 6px; color: var(--muted); text-transform: uppercase; letter-spacing: 0.5px; }
.audit-item { display: flex; gap: 6px; padding: 6px 8px; margin-bottom: 4px; background: var(--bg); border-radius: 6px; border-left: 3px solid var(--border); }
.audit-item.risk-高 { border-left-color: var(--danger); }
.audit-item.risk-中 { border-left-color: var(--warn); }
.audit-item.risk-低 { border-left-color: var(--success); }
.audit-item-tag { font: 500 10px/1 var(--font-mono); padding: 1px 5px; border-radius: 4px; height: fit-content; flex-shrink: 0; margin-top: 1px; }
.tag-高 { background: var(--danger-soft); color: var(--danger); }
.tag-中 { background: var(--warn-soft); color: var(--warn); }
.tag-低 { background: var(--success-soft); color: var(--success); }
.audit-item-body { flex: 1; min-width: 0; }
.audit-item-body strong { font: 600 11px/1.3 var(--font-body); display: block; }
.audit-item-body p { font: 400 10px/1.4 var(--font-body); color: var(--muted); margin: 2px 0 0; }

/* AI Modal */
.ai-modal-mask { position: fixed; inset: 0; background: rgba(0,0,0,0.4); display: grid; place-items: center; z-index: 1000; }
.ai-modal { background: var(--surface); border-radius: var(--radius-lg); padding: 32px 40px; text-align: center; min-width: 280px; }
.ai-modal-title { font: 600 14px/1.4 var(--font-body); margin: 16px 0 4px; }
.ai-modal-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.state-box { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 40px 20px; gap: 8px; text-align: center; }
.state-box h3 { font: 600 14px/1.3 var(--font-body); margin: 0; }
.state-box p { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }

/* Spinner */
.spinner { width: 24px; height: 24px; border: 2px solid var(--border); border-top-color: var(--accent); border-radius: 50%; animation: spin 0.8s linear infinite; }
.spinner-sm { width: 14px; height: 14px; border-width: 1.5px; }
@keyframes spin { to { transform: rotate(360deg); } }

/* Toast */
.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 10px 16px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 13px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-8px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
.toast.success { border-left: 3px solid var(--success); }
.toast.info { border-left: 3px solid var(--info); }
.toast.warning { border-left: 3px solid var(--warning); }
.toast.danger { border-left: 3px solid var(--danger); }

/* 小号抽屉 */
.drawer-sm {
  width: 420px;
  max-width: 90vw;
  height: 100%;
  background: var(--surface);
  display: flex;
  flex-direction: column;
  box-shadow: -8px 0 32px rgba(0,0,0,0.12);
}
.detail-pairs { display: grid; margin: 0; }
.pair {
  display: grid;
  grid-template-columns: 80px 1fr;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}
.pair.no-border { border-bottom: 0; }
.pair dt { font: 500 12px/1.5 var(--font-body); color: var(--muted); }
.pair dd { font: 400 13px/1.5 var(--font-body); color: var(--fg); margin: 0; }
.pair .diagnosis-text { font-weight: 500; color: var(--accent); }

/* Drawer 过渡 */
.drawer-enter-active, .drawer-leave-active { transition: opacity 0.2s var(--ease-out); }
.drawer-enter-active .drawer, .drawer-leave-active .drawer { transition: transform 0.25s var(--ease-out); }
.drawer-enter-active .drawer-sm, .drawer-leave-active .drawer-sm { transition: transform 0.25s var(--ease-out); }
.drawer-enter-from, .drawer-leave-to { opacity: 0; }
.drawer-enter-from .drawer, .drawer-leave-to .drawer { transform: translateX(100%); }
.drawer-enter-from .drawer-sm, .drawer-leave-to .drawer-sm { transform: translateX(100%); }
</style>

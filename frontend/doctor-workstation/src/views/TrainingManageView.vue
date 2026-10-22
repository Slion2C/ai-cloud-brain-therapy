<template>
  <section class="manage">
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div v-if="draftsLoading || bannerDrafts.length" class="created-notice draft-bar" role="status">
      <p>未发布草稿</p>
      <p v-if="draftsLoading && !bannerDrafts.length" class="small">正在读取草稿…</p>
      <button v-for="draftCase in bannerDrafts.slice(0, 5)" :key="draftCase.id" type="button" class="primary" :disabled="openingId === draftCase.id" @click="focusCase(draftCase.id)">{{ openingId === draftCase.id ? '正在打开…' : `继续修改 ${draftCase.caseCode}` }}</button>
    </div>

    <section v-if="isOutpatientTeacher" class="panel real-capture" aria-labelledby="real-capture-title">
      <header class="panel-head">
        <div><h3 id="real-capture-title">从真实就诊创建实训</h3><p class="small">默认只显示能直接创建的完整就诊。缺阶段的记录改筛选后查看，到病历里补齐。</p></div>
        <div class="row">
          <router-link to="/medical-history">打开病历首页</router-link>
          <button type="button" :disabled="busy" @click="loadSourceVisits">刷新</button>
        </div>
      </header>
      <div class="capture-filter">
        <label>搜索患者或科室 <input v-model="sourceKeyword" placeholder="姓名、科室" @keyup.enter="querySourceVisits" /></label>
        <label>就诊起始日 <input v-model="sourceFrom" type="date" @change="querySourceVisits" /></label>
        <label>就诊结束日 <input v-model="sourceTo" type="date" @change="querySourceVisits" /></label>
        <label>流程完成度 <select v-model="sourceCompletion" @change="querySourceVisits"><option value="ALL">全部已完成就诊</option><option value="READY">可创建完整病例</option><option value="MISSING">缺少阶段</option></select></label>
        <button type="button" :disabled="busy || sourceLoading" @click="querySourceVisits">查询</button>
      </div>
      <p v-if="sourceLoading" class="small" role="status">正在读取已完成就诊…</p>
      <p v-if="!sourceVisits.length && !sourceLoading" class="small">{{ sourceCompletion === 'READY' ? '没有可直接创建的完整就诊。把筛选改成「缺少阶段」可查看还要补齐的记录。' : '暂无符合条件的就诊记录。' }}</p>
      <div v-for="visit in sourceVisits" :key="visit.registrationId" class="source-visit" :class="{ selected: selectedVisit === visit.registrationId }">
        <div class="source-main">
          <strong>{{ visit.patientName }}</strong>
          <span>{{ visit.age ?? '—' }}岁 · {{ visit.gender || '—' }} · {{ visit.departmentName || '未分科' }} · {{ visit.visitDate }}</span>
        </div>
        <div class="source-progress" aria-label="流程完成度">
          <span :class="visit.triageReady ? 'ok' : 'missing'">分诊</span>
          <span :class="visit.consultationReady ? 'ok' : 'missing'">问诊</span>
          <span :class="visit.confirmedExamCount > 0 ? 'ok' : 'missing'">影像 {{ visit.confirmedExamCount }}/{{ visit.examCount }}</span>
          <span :class="visit.completedLabCount > 0 ? 'ok' : 'missing'">检验 {{ visit.completedLabCount }}/{{ visit.labCount }}</span>
        </div>
        <div class="source-action">
          <button v-if="visit.ready" type="button" class="primary" :disabled="busy || captureLoading || captureRunning" @click="captureVisit(visit)">创建病例</button>
          <router-link v-else class="source-open-visit" :to="`/patient-detail?registrationId=${visit.registrationId}`">补齐流程</router-link>
        </div>
      </div>
      <nav v-if="sourceVisits.length || sourcePage > 0" class="row" aria-label="来源就诊分页">
        <button type="button" :disabled="sourceLoading || sourcePage === 0" @click="changeSourcePage(-1)">上一页</button>
        <span>第 {{ sourcePage + 1 }} 页</span>
        <button type="button" :disabled="sourceLoading || sourceVisits.length < sourcePageSize" @click="changeSourcePage(1)">下一页</button>
      </nav>
      <div v-if="captureJob" class="capture-job" role="status" aria-live="polite">
        <div class="panel-head"><strong>采集任务 #{{ captureJob.captureJobId }}</strong><span>{{ captureStatusLabel[captureJob.status] }} · {{ captureJob.progress }}%</span></div>
        <p class="small">{{ captureJob.currentStage }}</p><progress :value="captureJob.progress" max="100" aria-label="真实病例采集进度" />
        <ol class="capture-timeline"><li v-for="event in captureJob.timeline" :key="`${event.eventType}-${event.createdAt}`"><b>{{ captureEventLabel[event.eventType] || event.eventType }}</b>：{{ event.summary }} <small>来源 {{ event.sourceCount }} 项 · {{ fmt(event.createdAt) }}<template v-if="event.versionHash"> · 版本 {{ event.versionHash.slice(0, 12) }}</template></small></li></ol>
        <p v-if="captureJob.status === 'FAILED'" class="error">{{ captureJob.failureReason }}</p>
        <button v-if="captureJob.status === 'FAILED'" type="button" :disabled="captureLoading" @click="retryCaptureJob">重新采集</button>
        <div v-if="captureJob.status === 'READY_FOR_REVIEW'" class="created-notice" role="status" aria-live="polite">
          <p>{{ createdNoticeText }}</p>
          <button type="button" class="primary" @click="goPublish">前往发布</button>
        </div>
      </div>
    </section>

    <section class="panel" aria-labelledby="inv-title">
      <header class="panel-head">
        <h3 id="inv-title">场次邀请码</h3>
        <button type="button" :disabled="busy" @click="exportCsv">导出作答 CSV</button>
      </header>
      <form class="inline" @submit.prevent="addInvite">
        <label>场次名称 <input v-model="inviteForm.label" maxlength="64" placeholder="如 9月30日第1场" /></label>
        <label>人数上限 <input v-model.number="inviteForm.maxUses" type="number" min="1" max="500" /></label>
        <label>有效期至 <input v-model="inviteForm.expiresAt" type="datetime-local" /></label>
        <button type="submit" class="primary" :disabled="busy">生成邀请码</button>
      </form>
      <div v-if="newCode" class="code-once" role="status">
        <p>新邀请码：<strong>{{ newCode }}</strong></p>
        <p class="share-note">学生注册链接。之后也可以在该场次的「查看邀请码」里再次打开。</p>
        <div class="share-link-row">
          <input :value="inviteLink" readonly aria-label="学生注册链接" />
          <button type="button" @click="copyInviteLink">{{ copyLinkLabel }}</button>
        </div>
        <small>学生打开链接后填写学号和密码。注册链接不会自动登录。</small>
      </div>
      <table v-if="invites.length">
        <thead><tr><th>场次</th><th>已用 / 上限</th><th>有效期至</th><th>状态</th><th></th></tr></thead>
        <tbody>
          <tr v-for="inv in invites" :key="inv.id">
            <td>{{ inv.label }}</td><td>{{ inv.usedCount }} / {{ inv.maxUses }}</td><td>{{ fmt(inv.expiresAt) }}</td>
            <td>{{ inv.enabled ? '可用' : '已停用' }}</td>
            <td><button type="button" :disabled="busy" @click="toggleInvite(inv.id, !inv.enabled)">{{ inv.enabled ? '停用' : '启用' }}</button></td>
          </tr>
        </tbody>
      </table>
    </section>

    <details class="panel legacy-panel" aria-labelledby="new-title">
      <summary id="new-title">高级兼容入口：从已确认的检查任务手动创建</summary>
      <p class="small legacy-note">适用于旧数据或检查医生协作场景。门诊真实就诊请从患者病历中的“转为实训项目”进入，避免手动填写单号。</p>
      <p class="small">先在检查工作台完成 AI 识别并确认所见，再填写该检查单号与识别任务号。系统会复制当前确认版作为快照，之后改动原订单不影响案例。</p>
      <form class="grid" @submit.prevent="addCase">
        <label>检查单号 <input v-model.number="caseForm.orderId" type="number" min="1" required /></label>
        <label>识别任务号 <input v-model.number="caseForm.taskId" type="number" min="1" required /></label>
        <label>案例编号 <input v-model="caseForm.caseCode" maxlength="32" placeholder="如 US-ABN-01" required /></label>
        <label>标题 <input v-model="caseForm.title" maxlength="128" required /></label>
        <label>分类
          <select v-model="caseForm.category">
            <option v-for="(label, code) in TRAINING_CATEGORY_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>专题
          <select v-model="caseForm.topic">
            <option value="">稍后选择</option>
            <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
          </select>
        </label>
        <label>数据来源类型
          <select v-model="caseForm.provenanceType" required>
            <option value="" disabled>请选择</option>
            <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>来源与授权 <input v-model="caseForm.provenance" maxlength="255" placeholder="如 公开教学图像 / 已脱敏院内病例" required /></label>
        <label class="wide">派生说明（选填） <input v-model="caseForm.derivationNote" maxlength="255" placeholder="如 对原图做了裁剪或模糊" /></label>
        <button type="submit" class="primary" :disabled="busy">创建草稿</button>
      </form>
    </details>

    <details class="panel legacy-panel" aria-labelledby="staged-title">
      <summary id="staged-title">高级兼容入口：从挂号记录手动创建分阶段病例</summary>
      <p class="small legacy-note">门诊医生可直接在患者病历中发起，系统会自动携带完整就诊上下文。</p>
      <p class="small">填写挂号记录编号。系统读取该次就诊的问诊记录、开立的检查检验、已确认的检查 AI 所见和已完成的检验结果，复制为快照，不保留患者、挂号和单号。只能使用虚构患者、公开数据或已授权脱敏的病例。</p>
      <form class="grid" @submit.prevent="addStaged">
        <label>挂号记录编号 <input v-model.number="stagedForm.registrationId" type="number" min="1" required /></label>
        <label>案例编号 <input v-model="stagedForm.caseCode" maxlength="32" placeholder="如 SC-PNEU-01" required /></label>
        <label>标题 <input v-model="stagedForm.title" maxlength="128" placeholder="不要写患者姓名" required /></label>
        <label>分类
          <select v-model="stagedForm.category">
            <option v-for="(label, code) in TRAINING_CATEGORY_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>专题
          <select v-model="stagedForm.topic">
            <option value="">稍后选择</option>
            <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
          </select>
        </label>
        <label>数据来源类型
          <select v-model="stagedForm.provenanceType" required>
            <option value="" disabled>请选择</option>
            <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>来源与授权说明 <input v-model="stagedForm.provenance" maxlength="255" placeholder="如 虚构患者，教学演示" required /></label>
        <label class="wide">派生说明（选填） <input v-model="stagedForm.derivationNote" maxlength="255" /></label>
        <button type="submit" class="primary" :disabled="busy">创建草稿</button>
      </form>
    </details>

    <details class="panel legacy-panel" aria-labelledby="lab-title">
      <summary id="lab-title">高级兼容入口：从挂号记录手动创建检验判读题</summary>
      <p class="small legacy-note">门诊医生可直接在患者病历中发起，系统会自动带入该次就诊的检验结果。</p>
      <p class="small">系统读取该次就诊已完成的检验结果，只保留年龄、性别、主诉和检验数值，答案默认按报告标记和参考范围计算。学生只看报告，逐项判断偏高、偏低或正常。</p>
      <form class="grid" @submit.prevent="addLab">
        <label>挂号记录编号 <input v-model.number="labForm.registrationId" type="number" min="1" required /></label>
        <label>案例编号 <input v-model="labForm.caseCode" maxlength="32" placeholder="如 LAB-CBC-01" required /></label>
        <label>标题 <input v-model="labForm.title" maxlength="128" placeholder="不要写诊断" required /></label>
        <label>分组
          <select v-model="labForm.group">
            <option value="">稍后选择</option>
            <option v-for="[code, label] in TRAINING_GROUPS.LAB" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>专题
          <select v-model="labForm.topic">
            <option value="">稍后选择</option>
            <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
          </select>
        </label>
        <label>数据来源类型
          <select v-model="labForm.provenanceType" required>
            <option value="" disabled>请选择</option>
            <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>来源与授权说明 <input v-model="labForm.provenance" maxlength="255" placeholder="如 虚构数值，教学演示" required /></label>
        <button type="submit" class="primary" :disabled="busy">创建草稿</button>
      </form>
    </details>

    <section class="panel workspace" aria-labelledby="cases-title">
      <header class="panel-head">
        <div><h3 id="cases-title">我的实训题</h3><p class="small">上方是已经上线、学生可以作答的题。下方是还在修改的草稿。采集、邀请码和医学审核在本页更下面。</p>
          <div v-if="createdNotice" class="created-notice inline" role="status">
            <p>{{ createdNoticeText }}</p>
            <button type="button" class="primary" @click="goPublish">前往发布</button>
          </div>
        </div>
      </header>

      <section class="live-list" aria-labelledby="live-title">
        <div class="panel-head">
          <h3 id="live-title">已上线</h3>
          <span class="small">{{ publishedCases.length }} 题</span>
        </div>
        <p class="small">这些题已经发布。可以在这里新增场次，或给某一题追加可见场次。题目内容已锁定，要改题请先下线。</p>
        <form class="inline session-create" @submit.prevent="addInvite">
          <label>新场次名称 <input v-model="inviteForm.label" maxlength="64" placeholder="如 10月16日第2场" required /></label>
          <label>人数上限 <input v-model.number="inviteForm.maxUses" type="number" min="1" max="500" required /></label>
          <label>有效期至 <input v-model="inviteForm.expiresAt" type="datetime-local" required /></label>
          <button type="submit" class="primary" :disabled="busy">新增场次</button>
        </form>
        <div v-if="newCode" class="code-once" role="status">
          <p>新邀请码：<strong>{{ newCode }}</strong></p>
          <p class="share-note">邀请码只显示这一次。把注册链接发给本场学生，打开后邀请码会自动填入。</p>
          <div class="share-link-row">
            <input :value="inviteLink" readonly aria-label="学生注册链接" />
            <button type="button" @click="copyInviteLink">{{ copyLinkLabel }}</button>
          </div>
        </div>
        <p v-if="!casesLoaded" class="small">正在读取已上线病例…</p>
        <p v-else-if="!publishedCases.length" class="small">还没有已上线的病例。</p>
        <ul v-else class="live-cards">
          <li v-for="c in publishedCases" :id="`training-case-${c.id}`" :key="c.id" class="live-card" tabindex="-1">
            <div class="live-card-head">
              <div>
                <span class="code">{{ c.caseCode }}</span>
                <strong>{{ c.title }}</strong>
                <p class="live-meta">{{ TYPE_LABEL[c.caseType] }} · {{ c.topic ? TRAINING_TOPIC_LABEL[c.topic] : '未选专题' }} · 已提交 {{ c.submittedCount }} 人</p>
              </div>
              <button type="button" :disabled="busy" @click="setStatus(c.id, 'RETIRED')">下线</button>
            </div>
            <div class="session-summary">
              <span class="summary-label">可见场次</span>
              <span v-if="!sessionLabelList(c).length" class="muted-chip">未分配</span>
              <span v-for="(label, index) in sessionLabelList(c)" :key="`${c.id}-${index}`" class="session-chip">{{ label }}</span>
            </div>
            <details class="session-edit">
              <summary>调整场次</summary>
              <p v-if="!invites.length" class="small">还没有场次。先在上方填写名称并点「新增场次」。</p>
              <div v-else class="session-choices" role="group" :aria-label="`${c.caseCode} 可见场次`">
                <label v-for="invite in invites" :key="invite.id" class="assignment-option session-choice">
                  <input type="checkbox" :checked="assignmentDraft(c).includes(invite.id)" :disabled="busy || !invite.enabled"
                    @change="toggleAssignment(c, invite.id, ($event.target as HTMLInputElement).checked)" />
                  <span class="session-name">{{ invite.label }}</span>
                  <small>{{ invite.enabled ? `${invite.usedCount}/${invite.maxUses}` : '已停用' }}</small>
                  <button type="button" class="session-code-btn" @click.stop.prevent="showInviteCode(invite.id)">{{ codeInviteId === invite.id ? '收起邀请码' : '查看邀请码' }}</button>
                </label>
              </div>
              <div v-if="inviteForCode" class="invite-share">
                <p class="share-title">{{ inviteForCode.label }} 的注册链接</p>
                <template v-if="inviteForCode.code">
                  <p>邀请码 <strong>{{ inviteForCode.code }}</strong></p>
                  <div class="share-link-row">
                    <input :value="buildStudentRegisterLink(inviteForCode.code)" readonly aria-label="学生注册链接" />
                    <button type="button" @click="copyInviteLink(inviteForCode.code)">{{ copyLinkLabel }}</button>
                  </div>
                </template>
                <template v-else>
                  <p class="small">这个场次创建时没有留下邀请码。生成新码后，之前发出的旧码不能再注册。</p>
                  <button type="button" class="primary" :disabled="busy" @click="renewInviteCode(inviteForCode.id)">生成新邀请码</button>
                </template>
              </div>
            </details>
          </li>
        </ul>
      </section>

      <section class="draft-list" aria-labelledby="draft-title">
        <div class="panel-head">
          <h3 id="draft-title">草稿</h3>
          <span class="small">{{ draftCases.length }} 题</span>
        </div>
        <p class="small">未发布的题在这里修改。发布成功后会从这里移到「已上线」。</p>
        <p v-if="casesLoaded && !draftCases.length" class="small">没有草稿。</p>
      <article v-for="c in pagedCases" :id="`training-case-${c.id}`" :key="c.id" class="case" tabindex="-1" :class="{ 'captured-focus': c.id === captureJob?.caseId }">
        <header class="panel-head">
          <div><span class="code">{{ c.caseCode }}</span> <strong>{{ c.title }}</strong>
            <span class="small"> · {{ TYPE_LABEL[c.caseType] }} · {{ TRAINING_ORIGIN_LABEL[c.origin] }} · {{ TRAINING_TRACK_LABEL[c.track] }} / {{ c.group ? groupLabel(c.track, c.group) : '未选分组' }}
              · {{ TRAINING_CATEGORY_LABEL[c.category] }} · {{ c.topic ? TRAINING_TOPIC_LABEL[c.topic] : '未选专题' }} · {{ STATUS_LABEL[c.status] }} · 已提交 {{ c.submittedCount }} 人</span></div>
          <div class="row">
            <button v-if="c.status === 'DRAFT' && consentRequired(c)"
              type="button" :disabled="busy || !!consentBlocked(c) || (!!c.consentStatus && ['PENDING', 'CONSENTED'].includes(c.consentStatus))"
              :title="consentBlocked(c) || undefined"
              @click="requestConsent(c)">
              {{ c.consentStatus === 'PENDING' ? '等待患者确认' : c.consentStatus === 'CONSENTED' ? '已获患者授权' : '申请患者授权' }}
            </button>
            <span v-if="c.status === 'DRAFT' && consentRequired(c) && consentBlocked(c)" class="publish-block">{{ consentBlocked(c) }}</span>
            <button v-if="c.status === 'DRAFT' && c.caseType !== 'LAB_READING'" type="button" :disabled="busy" @click="saveKey(c.id)">保存答案键</button>
            <button v-if="c.status === 'DRAFT'" type="button" class="primary" :disabled="busy || !!publishBlock(c)"
              :title="publishBlock(c)" @click="setStatus(c.id, 'PUBLISHED')">发布</button>
            <span v-if="c.status === 'DRAFT' && publishBlock(c)" class="publish-block">还不能发布：{{ publishBlock(c) }}</span>
            <button v-if="c.status === 'PUBLISHED'" type="button" :disabled="busy" @click="setStatus(c.id, 'RETIRED')">下线</button>
          </div>
        </header>
        <details class="case-details" :open="openCaseIds.has(c.id)" @toggle="onCaseDetailsToggle(c.id, $event)">
          <summary class="case-summary"><strong>{{ c.status === 'DRAFT' ? '继续修改' : '查看病例详情' }}</strong><span class="small">{{ c.status === 'DRAFT' ? '挑战设置、场次、隐私核对和答案键' : '已发布，题目内容已锁定' }}</span></summary>
          <section v-if="c.origin === 'TEACHER'" class="assignment-box" aria-label="场次可见范围">
          <div class="assignment-head">
            <div><strong>可见场次</strong><span class="small">只有已分配场次的学生能看到并作答</span></div>
            <span class="small">{{ c.status !== 'DRAFT' ? '已发布，场次已锁定' : busy ? '正在保存场次…' : '勾选后自动保存' }}</span>
          </div>
          <p v-if="!invites.length" class="small">还没有可用场次，请先创建邀请码。</p>
          <div v-else class="assignment-options">
            <label v-for="invite in invites" :key="invite.id" class="assignment-option">
              <input type="checkbox" :checked="assignmentDraft(c).includes(invite.id)" :disabled="busy || c.status !== 'DRAFT'"
                @change="toggleAssignment(c, invite.id, ($event.target as HTMLInputElement).checked)" />
              <span>{{ invite.label }}</span><small>{{ invite.usedCount }} / {{ invite.maxUses }} 人</small>
            </label>
          </div>
          <p v-if="c.status === 'DRAFT' && !(c.assignedInviteIds || []).length" class="small assignment-warning">{{ assignmentDraft(c).length ? '场次已勾选，正在写入服务器…' : '发布前至少选择一个场次。' }}</p>
        </section>
        <ChallengeSettings :c="c" :busy="busy" :run="run" @saved="replaceCase" />
        <p v-if="c.status === 'DRAFT' && publishBlock(c)" class="small">发布前：{{ publishBlock(c) }}</p>
        <section v-if="consentRequired(c)" class="consent-box" aria-label="患者授权状态">
          <strong>患者授权</strong>
          <span>内容版本 {{ c.contentRevision || 1 }}</span>
          <span v-if="c.consentStatus === 'PENDING'" class="consent-pending">等待患者确认</span>
          <span v-else-if="c.consentStatus === 'CONSENTED'" class="consent-ok">已授权{{ c.consentExpiresAt ? `，有效至 ${fmt(c.consentExpiresAt)}` : '' }}</span>
          <span v-else-if="c.consentStatus === 'DECLINED'" class="consent-block">患者已拒绝，请修改内容后重新申请</span>
          <span v-else-if="c.consentStatus === 'EXPIRED'" class="consent-block">授权已过期，请重新申请</span>
          <span v-else-if="c.consentStatus === 'WITHDRAWN'" class="consent-block">授权已撤回，案例不能发布</span>
          <span v-else-if="c.consentStatus === 'SUPERSEDED'" class="consent-block">版本已变化，需要重新授权</span>
          <span v-else class="small">尚未申请</span>
        </section>
        <template v-if="c.caseType === 'LAB_READING'">
          <p class="small">来源：{{ c.provenanceType ? TRAINING_PROVENANCE_LABEL[c.provenanceType] : '未选择类型' }} · {{ c.provenance }}<template v-if="c.derivationNote">；{{ c.derivationNote }}</template></p>
          <LabReadingEditor :c="c" :busy="busy" :run="run" @saved="replaceCase" />
        </template>
        <template v-else-if="c.caseType === 'STAGED'">
          <p class="small">来源：{{ c.provenanceType ? TRAINING_PROVENANCE_LABEL[c.provenanceType] : '未选择类型' }} · {{ c.provenance }}<template v-if="c.derivationNote">；{{ c.derivationNote }}</template></p>
          <StagedCaseEditor :c="c" :busy="busy" :run="run" @saved="replaceCase" />
          <h4 class="sub">阶段 3 · 检查所见答案键</h4>
          <p v-if="!c.aiFindings.length" class="small">没有检查所见。</p>
        </template>
        <template v-else>
          <p class="small">来源类型：{{ c.provenanceType ? TRAINING_PROVENANCE_LABEL[c.provenanceType] : '未选择类型' }} · 检查单 {{ c.sourceOrderId }} / 任务 {{ c.sourceTaskId }} 第 {{ c.sourceVersion }} 版</p>
          <section class="privacy" aria-label="隐私核对">
            <label v-if="c.status === 'DRAFT'" class="inline-select">数据来源类型
              <select :value="c.provenanceType ?? ''" :disabled="busy" @change="setProvenance(c.id, ($event.target as HTMLSelectElement).value as TrainingProvenanceType)">
                <option value="" disabled>请选择</option>
                <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
              </select>
            </label>
            <p v-if="c.privacyHits?.length" class="hits" role="alert">以下内容可能含该患者的身份信息，请先修改：{{ c.privacyHits.join('、') }}</p>
            <p v-else class="small">自动扫描未发现该患者的姓名、电话、用户名或挂号号。扫描不能代替人工核对。</p>
            <p v-if="c.mediaReviewIssues?.length" class="hits media-review" role="alert">影像需要人工复核：{{ c.mediaReviewIssues.join('、') }}。请确认影像中没有可识别文字后，再勾选下方隐私核对。</p>
            <label class="confirm">
              <input type="checkbox" :checked="!!c.privacyConfirmedAt" :disabled="c.status !== 'DRAFT' || busy || !!c.privacyHits?.length"
                @change="confirmPrivacy(c.id, ($event.target as HTMLInputElement).checked)" />
              我已核对全部学生可见内容和图像，不含可识别患者身份的信息
            </label>
            <label v-if="c.mediaReviewIssues?.length" class="confirm">
              <input type="checkbox" :checked="!!c.mediaReviewConfirmedAt" :disabled="c.status !== 'DRAFT' || busy || !!c.privacyHits?.length" @change="confirmMediaReview(c.id, ($event.target as HTMLInputElement).checked)" />
              我已逐张核对影像，确认没有可识别患者文字
            </label>
            <p v-if="c.privacyConfirmedAt" class="small">已确认：{{ c.privacyConfirmedAt.replace('T', ' ').slice(0, 16) }}。之后任何修改都会清除确认。</p>
          </section>
        </template>
        <div v-for="(f, i) in c.aiFindings" :key="i" class="key-row">
          <p><strong>第 {{ i + 1 }} 条</strong> {{ f.structure }}：{{ f.description }} <span class="small">来源 {{ f.sourceRefs?.join('、') || '未标注' }}</span></p>
          <fieldset :disabled="c.status !== 'DRAFT' || busy">
            <legend class="sr-only">第 {{ i + 1 }} 条答案键</legend>
            <label><input v-model="keyDraft(c)[i].expected" type="radio" :name="`k${c.id}-${i}`" value="ACCEPT" /> 应采纳</label>
            <label><input v-model="keyDraft(c)[i].expected" type="radio" :name="`k${c.id}-${i}`" value="REJECT" /> 应拒绝</label>
            <span class="reasons">
              <label v-for="(label, code) in TRAINING_REASON_LABEL" :key="code"><input v-model="keyDraft(c)[i].keyReasons" type="checkbox" :value="code" /> {{ label }}</label>
            </span>
            <input v-model="keyDraft(c)[i].note" class="key-note" maxlength="200" placeholder="一句说明，提交后展示给学生" />
          </fieldset>
        </div>
          <label v-if="c.caseType !== 'LAB_READING'" class="wide small">AI 与教师版的差异说明
            <textarea v-model="noteDraft[c.id]" rows="2" maxlength="500" :disabled="c.status !== 'DRAFT' || busy" />
          </label>
        </details>
      </article>
      <nav v-if="casePageCount > 1" class="case-pagination" aria-label="草稿分页">
        <button type="button" :disabled="casePage === 0" @click="casePage--">上一页</button>
        <span>第 {{ casePage + 1 }} / {{ casePageCount }} 页，共 {{ draftCases.length }} 个草稿</span>
        <button type="button" :disabled="casePage >= casePageCount - 1" @click="casePage++">下一页</button>
      </nav>
      </section>

      <details v-if="retiredCases.length" class="retired-list">
        <summary>已下线（{{ retiredCases.length }}）</summary>
        <table class="live-table">
          <thead><tr><th scope="col">编号</th><th scope="col">标题</th><th scope="col">题型</th></tr></thead>
          <tbody>
            <tr v-for="c in retiredCases" :key="c.id">
              <td class="code">{{ c.caseCode }}</td>
              <td>{{ c.title }}</td>
              <td>{{ TYPE_LABEL[c.caseType] }}</td>
            </tr>
          </tbody>
        </table>
      </details>
    </section>

    <div class="review-slot">
      <MedicalReviewPanel />
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { getDoctorInfo } from '@/api/client'
import StagedCaseEditor from '@/components/training/StagedCaseEditor.vue'
import LabReadingEditor from '@/components/training/LabReadingEditor.vue'
import ChallengeSettings from '@/components/training/ChallengeSettings.vue'
import MedicalReviewPanel from '@/components/training/MedicalReviewPanel.vue'
import { createInvite, createLabReadingCase, createStagedCase, createTeacherCase, downloadTrainingCsv, listInvites, listTeacherCases, listTeacherDrafts, fetchTeacherCase, requestTrainingConsent, updateCaseAssignments, updateInvite, updateTeacherCase, fetchTrainingSourceVisits, startTrainingCapture, fetchTrainingCapture, retryTrainingCapture, updateTrainingMediaReview, formatTrainingCaptureError, requestTrainingReview, rotateInviteCode } from '@/composables/useTraining'
import {
  TRAINING_CATEGORY_LABEL, TRAINING_GROUPS, TRAINING_ORIGIN_LABEL, TRAINING_PROVENANCE_LABEL, TRAINING_REASON_LABEL, TRAINING_TOPICS, TRAINING_TOPIC_LABEL,
  TRAINING_TRACK_LABEL, groupLabel,
} from '@/types/training'
import type { ConsultContent, ConsultKey, OrderContent, OrderKey, ResultContent, ResultKey, TrainingAnswerKey, TrainingCaseStatus, TrainingCaseType, TrainingCategory, TrainingInvite, TrainingProvenanceType, TrainingTeacherCase, TrainingTopic, TrainingSourceVisit, TrainingCaptureJob } from '@/types/training'

const STATUS_LABEL: Record<TrainingCaseStatus, string> = { DRAFT: '草稿', PUBLISHED: '已发布', RETIRED: '已下线' }
const TYPE_LABEL: Record<TrainingCaseType, string> = { STAGED: '分阶段病例', EXAM_FINDINGS: '单次检查', LAB_READING: '检验判读' }

const invites = ref<TrainingInvite[]>([]), cases = ref<TrainingTeacherCase[]>([])
const busy = ref(false), error = ref(''), newCode = ref(''), inviteLink = ref(''), copyLinkLabel = ref('复制链接')
const codeInviteId = ref<number | null>(null)
const inviteForm = reactive({ label: '', maxUses: 40, expiresAt: defaultExpiry() })
const caseForm = reactive({ orderId: undefined as number | undefined, taskId: undefined as number | undefined, caseCode: '', title: '', category: 'ABNORMAL' as TrainingCategory, topic: '' as TrainingTopic | '', provenanceType: '' as TrainingProvenanceType | '', provenance: '', derivationNote: '' })
const stagedForm = reactive({ registrationId: undefined as number | undefined, caseCode: '', title: '', category: 'ABNORMAL' as TrainingCategory, topic: '' as TrainingTopic | '', provenanceType: '' as TrainingProvenanceType | '', provenance: '', derivationNote: '' })
const labForm = reactive({ registrationId: undefined as number | undefined, caseCode: '', title: '', group: '', topic: '' as TrainingTopic | '', provenanceType: '' as TrainingProvenanceType | '', provenance: '' })
const keyDrafts = reactive<Record<number, TrainingAnswerKey[]>>({})
const assignmentDrafts = reactive<Record<number, number[]>>({})
const noteDraft = reactive<Record<number, string>>({})
const openCaseIds = reactive(new Set<number>())
const workspaceKey = 'training-manage-workspace'

function readWorkspace() {
  try {
    const raw = sessionStorage.getItem(workspaceKey)
    return raw ? JSON.parse(raw) as {
      openCaseIds?: number[]
      casePage?: number
      assignmentDrafts?: Record<string, number[]>
      noteDraft?: Record<string, string>
      keyDrafts?: Record<string, TrainingAnswerKey[]>
    } : null
  } catch { return null }
}

function persistWorkspace() {
  try {
    sessionStorage.setItem(workspaceKey, JSON.stringify({
      openCaseIds: [...openCaseIds],
      casePage: casePage.value,
      assignmentDrafts,
      noteDraft,
      keyDrafts,
    }))
  } catch { /* private mode */ }
}
const casePage = ref(0), casePageSize = 5
const orderedCases = computed(() => [
  ...cases.value.filter(item => item.status === 'DRAFT'),
  ...cases.value.filter(item => item.status !== 'DRAFT'),
])
const draftCases = computed(() => orderedCases.value.filter(item => item.status === 'DRAFT'))
const quickDrafts = ref<{ id: number; caseCode: string; title: string }[]>([])
const draftsLoading = ref(true)
const casesLoaded = ref(false)
const openingId = ref<number | null>(null)
const bannerDrafts = computed(() => {
  // Once the full case list is loaded, it is the source of truth. The slim
  // draft endpoint is only a placeholder and must not keep a published case
  // on the "继续修改" banner.
  if (casesLoaded.value) return draftCases.value
  const settled = new Set(cases.value.filter(item => item.status !== 'DRAFT').map(item => item.id))
  return quickDrafts.value.filter(item => !settled.has(item.id))
})
let pendingFocusId: number | null = null
const publishedCases = computed(() => cases.value.filter(item => item.status === 'PUBLISHED'))
const retiredCases = computed(() => cases.value.filter(item => item.status === 'RETIRED'))
const casePageCount = computed(() => Math.max(1, Math.ceil(draftCases.value.length / casePageSize)))
const pagedCases = computed(() => draftCases.value.slice(casePage.value * casePageSize, (casePage.value + 1) * casePageSize))
function sessionLabelList(c: TrainingTeacherCase) {
  return (c.assignedInviteIds || []).map(id => invites.value.find(invite => invite.id === id)?.label || `场次 ${id}`)
}
const sourceVisits = ref<TrainingSourceVisit[]>([]), sourceKeyword = ref(''), sourceFrom = ref(''), sourceTo = ref(''), sourceLoading = ref(true), selectedVisit = ref<number | null>(null)
const isOutpatientTeacher = computed(() => (getDoctorInfo()?.roleId || localStorage.getItem('doctorRoleId')) === 'doctor')
const sourcePage = ref(0), sourcePageSize = 5
const sourceCompletion = ref<'ALL' | 'READY' | 'MISSING'>('READY')
let sourceRequest = 0
const captureJob = ref<TrainingCaptureJob | null>(null), captureLoading = ref(false)
const createdNotice = ref<{ caseId: number | null; caseCode: string; title: string } | null>(null)
const createdNoticeText = computed(() => {
  const n = createdNotice.value
  return n ? `草稿已创建：${n.caseCode} ${n.title}。请到本页下方「病例与答案键」发布。` : '草稿已创建，请到本页下方「病例与答案键」发布。'
})
const captureRunning = computed(() => !!captureJob.value && !['READY_FOR_REVIEW', 'FAILED'].includes(captureJob.value.status))
let captureTimer: number | undefined, capturePollDelay = 1000, captureMounted = true
const captureStatusLabel: Record<string, string> = { QUEUED: '排队中', COLLECTING: '采集中', REDACTING: '隐私扫描', AI_PROCESSING: 'AI脱敏', READY_FOR_REVIEW: '待医生复核', FAILED: '失败' }
const captureEventLabel: Record<string, string> = { PATIENT_AI_TRIAGE: 'AI分诊', OFFLINE_REGISTRATION: '线下挂号', DOCTOR_CONSULTATION: '医生问诊', EXAM_ORDER: '检查开单', EXAM_CONFIRMED: '影像确认', LAB_ORDER: '检验开单', LAB_COMPLETED: '检验完成', DEIDENTIFICATION: '脱敏处理' }

function defaultExpiry() {
  const d = new Date(Date.now() + 8 * 3600_000)
  return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}
/** Tooltip and hint for a disabled publish button; undefined when the case can be published. */
function publishBlock(c: TrainingTeacherCase): string | undefined {
  if (!c.topic || !c.difficulty) return '请先选择专题和难度星级并保存挑战设置'
  // Single-exam cases fall back to their profile group on the server.
  if (!c.group && c.caseType !== 'EXAM_FINDINGS') return '请先选择分组并保存挑战设置'
  if (c.origin === 'TEACHER' && Array.isArray(c.assignedInviteIds) && !c.assignedInviteIds.length) return '请先分配至少一个实训场次'
  if (c.caseType === 'EXAM_FINDINGS' && keyUnsaved(c)) return '答案键有未保存的修改，请先保存答案键'
  if (!c.provenanceType) return '请先选择数据来源类型'
  if (c.privacyHits?.length) return '请先清除隐私扫描命中项'
  if (!c.privacyConfirmedAt) return '请先完成隐私核对'
  if (c.mediaReviewIssues?.length && !c.mediaReviewConfirmedAt) return '请先逐张完成影像媒体复核'
  const staged = stagedPublishBlock(c)
  if (staged) return staged
  if (c.provenanceType === 'AUTHORIZED_DEIDENTIFIED' && c.medicalReviewApproved === false) return reviewWaitMessage(c)
  if (consentRequired(c) && c.consentStatus !== 'CONSENTED') {
    if (c.consentStatus === 'PENDING') return '请等待患者确认授权'
    if (c.consentStatus === 'SUPERSEDED') return '版本已变化，需要重新授权'
    if (c.consentStatus === 'DECLINED') return '患者已拒绝当前版本授权，请修改内容后重新申请'
    if (c.consentStatus === 'EXPIRED') return '患者授权已过期，请重新申请'
    if (c.consentStatus === 'WITHDRAWN') return '患者已撤回授权，不能发布'
    return '请先申请患者授权'
  }
  return undefined
}
function stagedPublishBlock(c: TrainingTeacherCase): string | undefined {
  if (c.caseType !== 'STAGED') return
  const consult = c.stages?.find(stage => stage.stageNo === 1)
  const consultKey = consult?.key as ConsultKey | undefined
  if (!(consultKey?.impression || '').trim()) return '发布前请填写问诊阶段的教师初步判断，并保存阶段 1'
  if (c.provenanceType !== 'AUTHORIZED_DEIDENTIFIED') {
    const content = consult?.content as ConsultContent | undefined
    if ((content?.questions?.length || 0) > 0 && !(consultKey?.keyQuestions || []).length) return '发布前请至少标记一个关键问题，并保存阶段 1'
    const order = c.stages?.find(stage => stage.stageNo === 2)
    const items = ((order?.key as OrderKey | undefined)?.items) || []
    const optionCount = ((order?.content as OrderContent | undefined)?.options || []).length
    if ((items.length || optionCount) && !items.some(item => item.level === 'REQUIRED')) return '开单答案至少要有一项必开，并保存阶段 2'
  }
  const result = c.stages?.find(stage => stage.stageNo === 3)
  const labs = ((result?.key as ResultKey | undefined)?.labs) || []
  const metricCount = ((result?.content as ResultContent | undefined)?.labs || []).reduce((count, block) => count + (block.metrics?.length || 0), 0)
  const total = Math.max(metricCount, labs.length)
  for (let index = 0; index < total; index += 1) {
    if (!labs.find(item => item.index === index)?.expected) return `发布前请为第 ${index + 1} 项检验指标选择正常、偏高或偏低，并保存阶段 3`
  }
  if ((c.aiFindings?.length || 0) > 0 && (c.answerKey || []).filter(item => item.expected).length < c.aiFindings.length) return '发布前请为每条检查所见填写答案键'
}

function reviewWaitMessage(c: TrainingTeacherCase) {
  if (c.medicalReviewStatus === 'CHANGES_REQUESTED') {
    return c.medicalReviewNote ? `其他教师要求修改：${c.medicalReviewNote}` : '其他教师要求修改后再提交审核'
  }
  return c.reviewPreferredName
    ? `等待其他临床教师审核，已请${c.reviewPreferredName}优先审核`
    : '等待其他临床教师审核'
}

function waitingForReview(c: TrainingTeacherCase) {
  const block = publishBlock(c)
  return !!block && (block.startsWith('等待其他临床教师审核') || block.startsWith('其他教师要求修改'))
}

async function askForReviews() {
  const waiting = cases.value.filter(waitingForReview)
  await Promise.all(waiting.map(async c => {
    try {
      const notice = await requestTrainingReview(c.id)
      if (!notice?.preferredReviewerName) return
      cases.value = cases.value.map(item => item.id === c.id ? { ...item, reviewPreferredName: notice.preferredReviewerName } : item)
    } catch { /* the publish hint still explains the wait */ }
  }))
}

function openReviewFromQuery() {
  const caseId = Number(new URLSearchParams(window.location.search).get('reviewCase'))
  if (!Number.isInteger(caseId) || caseId <= 0) return
  window.dispatchEvent(new CustomEvent('training-review-focus', { detail: { caseId } }))
}

function consentBlocked(c: TrainingTeacherCase): string {
  if (!c.privacyConfirmedAt) return '请先展开「查看病例详情」，勾选隐私核对，再申请患者授权'
  if (c.mediaReviewIssues?.length && !c.mediaReviewConfirmedAt) return '请先逐张完成影像媒体复核，再申请患者授权'
  return ''
}

function consentRequired(c: TrainingTeacherCase) {
  // A captured case has already been de-identified on the server, so it does not need a separate patient consent.
  if (c.capturedVisit) return false
  return c.provenanceType === 'AUTHORIZED_DEIDENTIFIED' && Object.prototype.hasOwnProperty.call(c, 'consentStatus')
}
/** The single-exam key is edited here; a draft that differs from what is saved has to be saved (and re-confirmed) first. */
function keyUnsaved(c: TrainingTeacherCase) {
  if (!keyDrafts[c.id]) return false
  const saved = (c.answerKey || []).map(k => ({ findingIndex: k.findingIndex, expected: k.expected, keyReasons: [...(k.keyReasons || [])].sort(), note: (k.note || '').trim() }))
  const draft = keyPayload(c).map(k => ({ ...k, keyReasons: [...k.keyReasons].sort() }))
  const norm = (ks: typeof draft) => JSON.stringify([...ks].sort((a, b) => a.findingIndex - b.findingIndex))
  return norm(draft) !== norm(saved) || (noteDraft[c.id]?.trim() || '') !== (c.disagreementNote || '')
}
function fmt(v: string) { return v ? v.replace('T', ' ').slice(0, 16) : '—' }

function onCaseDetailsToggle(id: number, event: Event) {
  const details = event.currentTarget as HTMLDetailsElement
  if (details.open) openCaseIds.add(id)
  else openCaseIds.delete(id)
}

async function focusCase(id: number) {
  if (!cases.value.some(c => c.id === id)) {
    openingId.value = id
    error.value = ''
    try {
      const full = await fetchTeacherCase(id)
      if (!cases.value.some(c => c.id === full.id)) cases.value = [full, ...cases.value]
      if (full.assignedInviteIds) assignmentDrafts[full.id] = [...full.assignedInviteIds]
    } catch (e) {
      error.value = e instanceof Error ? e.message : '打开草稿失败'
      return
    } finally { openingId.value = null }
  }
  const opened = cases.value.find(c => c.id === id)
  if (opened && opened.status !== 'DRAFT') {
    void nextTick(() => {
      const row = document.getElementById(`training-case-${id}`)
      if (!row) return
      row.scrollIntoView?.({ behavior: window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start' })
      row.focus({ preventScroll: true })
    })
    return
  }
  const index = draftCases.value.findIndex(c => c.id === id)
  if (index < 0) { pendingFocusId = id; return }
  casePage.value = Math.floor(index / casePageSize)
  openCaseIds.add(id)
  void nextTick(() => {
    const card = document.getElementById(`training-case-${id}`)
    const details = card?.querySelector('details.case-details') as HTMLDetailsElement | null
    if (!card) return
    if (details) details.open = true
    card.scrollIntoView?.({ behavior: window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start' })
    ;(card as HTMLElement).focus({ preventScroll: true })
  })
}

function handleCaseFocus(event: Event) {
  const id = (event as CustomEvent<{ caseId?: number }>).detail?.caseId
  if (typeof id === 'number' && Number.isSafeInteger(id)) focusCase(id)
}

function keyDraft(c: TrainingTeacherCase): TrainingAnswerKey[] {
  if (!keyDrafts[c.id]) {
    keyDrafts[c.id] = c.aiFindings.map((_, i) => {
      const k = c.answerKey?.find(x => x.findingIndex === i)
      return { findingIndex: i, expected: k?.expected as TrainingAnswerKey['expected'], keyReasons: [...(k?.keyReasons || [])], note: k?.note || '' }
    })
    noteDraft[c.id] = c.disagreementNote || ''
  }
  return keyDrafts[c.id]
}

async function run(task: () => Promise<void>) {
  busy.value = true; error.value = ''
  try { await task() } catch (e) { error.value = (e as Error).message } finally { busy.value = false }
}

function replaceCase(next: TrainingTeacherCase) {
  const isNew = !cases.value.some(c => c.id === next.id)
  cases.value = isNew ? [...cases.value, next] : cases.value.map(c => c.id === next.id ? next : c)
  if (next.status !== 'DRAFT') quickDrafts.value = quickDrafts.value.filter(item => item.id !== next.id)
  delete keyDrafts[next.id]
  if (next.assignedInviteIds) assignmentDrafts[next.id] = [...next.assignedInviteIds]
  if (isNew) {
    createdNotice.value = { caseId: next.id, caseCode: next.caseCode, title: next.title }
    focusCase(next.id)
  }
}

async function load() {
  // Loading the list must not lock the fields of cases that are already
  // rendered. Mutations still use run(), while this read-only refresh has its
  // own sourceLoading indicator above.
  error.value = ''
  try {
    const [inv, cs] = await Promise.all([listInvites(), listTeacherCases()])
    invites.value = inv || []; cases.value = cs || []
    casesLoaded.value = true
    casePage.value = Math.min(casePage.value, casePageCount.value - 1)
    Object.keys(assignmentDrafts).forEach(id => delete assignmentDrafts[Number(id)])
    cases.value.forEach(c => { if (c.assignedInviteIds) assignmentDrafts[c.id] = [...c.assignedInviteIds] })
    const workspace = readWorkspace()
    if (workspace) {
      const ids = new Set(cases.value.map(c => c.id))
      for (const id of workspace.openCaseIds || []) if (ids.has(id)) openCaseIds.add(id)
      if (typeof workspace.casePage === 'number') casePage.value = Math.min(workspace.casePage, casePageCount.value - 1)
      for (const [id, inviteIds] of Object.entries(workspace.assignmentDrafts || {})) {
        if (ids.has(Number(id))) assignmentDrafts[Number(id)] = validInviteIds(inviteIds)
      }
      for (const [id, note] of Object.entries(workspace.noteDraft || {})) {
        if (ids.has(Number(id))) noteDraft[Number(id)] = note
      }
      for (const [id, keys] of Object.entries(workspace.keyDrafts || {})) {
        if (ids.has(Number(id))) keyDrafts[Number(id)] = keys
      }
    }
    await askForReviews()
    if (pendingFocusId != null) {
      const id = pendingFocusId
      pendingFocusId = null
      focusCase(id)
    }
    for (const item of cases.value) {
      if (item.origin !== 'TEACHER' || item.status !== 'DRAFT') continue
      const local = validInviteIds(assignmentDrafts[item.id] || [])
      const server = item.assignedInviteIds || []
      if (local.length && !sameIds(local, server)) saveAssignments(item)
    }
  } catch (e) {
    error.value = (e as Error).message || '加载实训管理数据失败'
  }
}

watch([openCaseIds, assignmentDrafts, noteDraft, keyDrafts, casePage], persistWorkspace, { deep: true })

async function loadDraftSummaries() {
  try { quickDrafts.value = await listTeacherDrafts() || [] }
  catch { quickDrafts.value = [] }
  finally { draftsLoading.value = false }
}

async function loadSourceVisits() {
  if (!isOutpatientTeacher.value || typeof fetchTrainingSourceVisits !== 'function') {
    sourceLoading.value = false
    return
  }
  sourceLoading.value = true
  const request = ++sourceRequest
  try {
    const visits = await fetchTrainingSourceVisits({ keyword: sourceKeyword.value, from: sourceFrom.value, to: sourceTo.value, page: sourcePage.value, size: sourcePageSize, completion: sourceCompletion.value })
    if (captureMounted && request === sourceRequest) sourceVisits.value = visits || []
  } catch (e) { if (captureMounted && request === sourceRequest) error.value = (e as Error).message }
  finally { if (captureMounted && request === sourceRequest) sourceLoading.value = false }
}
async function querySourceVisits() { sourcePage.value = 0; await loadSourceVisits() }
async function changeSourcePage(delta: number) { sourcePage.value = Math.max(0, sourcePage.value + delta); await loadSourceVisits() }
async function captureVisit(visit: TrainingSourceVisit) {
  if (!visit.ready || captureLoading.value || captureRunning.value) return
  selectedVisit.value = visit.registrationId; captureLoading.value = true; error.value = ''; capturePollDelay = 1000
  try { captureJob.value = await startTrainingCapture(visit.registrationId); pollCapture() } catch (e) { error.value = formatTrainingCaptureError(e) } finally { captureLoading.value = false }
}
function pollCapture() {
  if (captureTimer) window.clearTimeout(captureTimer)
  if (!captureMounted || !captureJob.value) return
  if (['READY_FOR_REVIEW', 'FAILED'].includes(captureJob.value.status)) { void finishCapture(); return }
  const jobId = captureJob.value.captureJobId
  captureTimer = window.setTimeout(async () => {
    if (!captureMounted || !captureJob.value || captureJob.value.captureJobId !== jobId) return
    try {
      const next = await fetchTrainingCapture(jobId)
      if (!captureMounted || captureJob.value?.captureJobId !== jobId) return
      captureJob.value = next
      capturePollDelay = Math.min(8000, Math.round(capturePollDelay * 1.5))
    } catch (e) {
      error.value = formatTrainingCaptureError(e)
      capturePollDelay = Math.min(8000, capturePollDelay * 2)
    }
    if (captureMounted) pollCapture()
  }, capturePollDelay)
}
async function retryCaptureJob() {
  if (!captureJob.value || captureLoading.value) return
  captureLoading.value = true
  capturePollDelay = 1000
  try { captureJob.value = await retryTrainingCapture(captureJob.value.captureJobId); pollCapture() } catch (e) { error.value = formatTrainingCaptureError(e) } finally { captureLoading.value = false }
}
function goPublish() {
  const id = createdNotice.value?.caseId
  if (id != null) focusCase(id)
  else document.getElementById('cases-title')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

async function finishCapture() {
  if (captureJob.value?.status !== 'READY_FOR_REVIEW' || !captureMounted) return
  const id = captureJob.value.caseId
  await load()
  if (!captureMounted) return
  if (id) focusCase(id)
  const c = id ? cases.value.find(x => x.id === id) : undefined
  createdNotice.value = { caseId: id ?? null, caseCode: c?.caseCode || '', title: c?.title || '' }
}

/**
 * A medical record can send the doctor here with ?captureJobId=… after starting
 * the conversion. Restore that task so the doctor never needs to copy an ID
 * into this page. Only the opaque capture job number is read from the URL; the
 * server remains responsible for authorisation and the patient data itself is
 * never placed in the query string.
 */
function queryCaptureJobId(): number | null {
  if (typeof window === 'undefined') return null
  const raw = new URLSearchParams(window.location.search).get('captureJobId')
  if (!raw || !/^\d+$/.test(raw)) return null
  const id = Number(raw)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

async function restoreCaptureFromQuery() {
  const jobId = queryCaptureJobId()
  if (!jobId || typeof fetchTrainingCapture !== 'function') return
  captureLoading.value = true
  error.value = ''
  capturePollDelay = 1000
  try {
    captureJob.value = await fetchTrainingCapture(jobId)
    selectedVisit.value = captureJob.value.registrationId
    if (captureRunning.value) pollCapture()
    else if (captureJob.value.status === 'READY_FOR_REVIEW') await finishCapture()
  } catch (e) {
    error.value = (e as Error).message || '无法读取这次实训转换任务'
  } finally {
    captureLoading.value = false
  }
}

function addInvite() {
  return run(async () => {
    if (!inviteForm.label.trim()) throw new Error('请填写场次名称')
    const created = await createInvite({ label: inviteForm.label.trim(), maxUses: inviteForm.maxUses, expiresAt: inviteForm.expiresAt })
    newCode.value = created.code || ''
    inviteLink.value = created.code ? buildStudentRegisterLink(created.code) : ''
    copyLinkLabel.value = '复制链接'
    invites.value = [created, ...invites.value.filter(item => item.id !== created.id)]
    codeInviteId.value = created.id
    inviteForm.label = ''
  })
}

const inviteForCode = computed(() => invites.value.find(item => item.id === codeInviteId.value) || null)

function showInviteCode(id: number) {
  codeInviteId.value = codeInviteId.value === id ? null : id
  copyLinkLabel.value = '复制链接'
}

function renewInviteCode(id: number) {
  return run(async () => {
    const next = await rotateInviteCode(id)
    invites.value = invites.value.map(item => item.id === id ? next : item)
    newCode.value = next.code || ''
    inviteLink.value = next.code ? buildStudentRegisterLink(next.code) : ''
    codeInviteId.value = id
  })
}

function buildStudentRegisterLink(code: string) {
  const base = import.meta.env.BASE_URL.replace(/\/$/, '')
  const encoded = encodeURIComponent(code)
  return `${window.location.origin}${base}/student-register/${encoded}?invite=${encoded}`
}

async function copyInviteLink(code?: string | Event) {
  const explicit = typeof code === 'string' ? code : ''
  const link = explicit ? buildStudentRegisterLink(explicit) : inviteLink.value
  if (!link) return
  try {
    await navigator.clipboard.writeText(link)
    copyLinkLabel.value = '已复制'
    window.setTimeout(() => { copyLinkLabel.value = '复制链接' }, 1800)
  } catch {
    copyLinkLabel.value = '请手动复制'
  }
}

function toggleInvite(id: number, enabled: boolean) {
  return run(async () => {
    const next = await updateInvite(id, { enabled })
    invites.value = invites.value.map(i => i.id === id ? next : i)
  })
}

function addCase() {
  return run(async () => {
    if (!caseForm.orderId || !caseForm.taskId) throw new Error('请填写检查单号和识别任务号')
    if (!caseForm.provenanceType) throw new Error('请选择数据来源类型')
    replaceCase(await createTeacherCase({ ...caseForm, orderId: caseForm.orderId, taskId: caseForm.taskId, provenanceType: caseForm.provenanceType as TrainingProvenanceType,
      topic: caseForm.topic || undefined, derivationNote: caseForm.derivationNote || undefined }))
    Object.assign(caseForm, { orderId: undefined, taskId: undefined, caseCode: '', title: '', topic: '', provenanceType: '', provenance: '', derivationNote: '' })
  })
}

function addStaged() {
  return run(async () => {
    if (!stagedForm.registrationId) throw new Error('请填写挂号记录编号')
    if (!stagedForm.provenanceType) throw new Error('请选择数据来源类型')
    replaceCase(await createStagedCase({ ...stagedForm, registrationId: stagedForm.registrationId, provenanceType: stagedForm.provenanceType,
      caseCode: stagedForm.caseCode.trim().toUpperCase(), topic: stagedForm.topic || undefined, derivationNote: stagedForm.derivationNote || undefined }))
    Object.assign(stagedForm, { registrationId: undefined, caseCode: '', title: '', topic: '', provenanceType: '', provenance: '', derivationNote: '' })
  })
}

function addLab() {
  return run(async () => {
    if (!labForm.registrationId) throw new Error('请填写挂号记录编号')
    if (!labForm.provenanceType) throw new Error('请选择数据来源类型')
    replaceCase(await createLabReadingCase({ registrationId: labForm.registrationId, caseCode: labForm.caseCode.trim().toUpperCase(), title: labForm.title,
      provenanceType: labForm.provenanceType, provenance: labForm.provenance, topic: labForm.topic || undefined, group: labForm.group || undefined }))
    Object.assign(labForm, { registrationId: undefined, caseCode: '', title: '', group: '', topic: '', provenanceType: '', provenance: '' })
  })
}

function keyPayload(c: TrainingTeacherCase) {
  return keyDraft(c).filter(k => k.expected).map(k => ({ ...k, note: k.note.trim() }))
}

function saveKey(id: number) {
  const c = cases.value.find(x => x.id === id)!
  return run(async () => { replaceCase(await updateTeacherCase(id, { answerKey: keyPayload(c), disagreementNote: noteDraft[id]?.trim() || '' })) })
}

function setStatus(id: number, status: TrainingCaseStatus) {
  const c = cases.value.find(x => x.id === id)!
  // Only the status: keys are saved beforehand (publishBlock checks it), and re-sending content would clear the privacy confirmation.
  if (status === 'PUBLISHED') {
    const reason = publishBlock(c)
    if (reason) { error.value = reason; return }
  }
  return run(async () => { replaceCase(await updateTeacherCase(id, { status })) })
}

/** Single-exam drafts created before the field existed get their data source type here. */
function setProvenance(id: number, provenanceType: TrainingProvenanceType) {
  return run(async () => { replaceCase(await updateTeacherCase(id, { provenanceType })) })
}

function confirmPrivacy(id: number, checked: boolean) {
  return run(async () => { replaceCase(await updateTeacherCase(id, { privacyConfirmed: checked })) })
}
function confirmMediaReview(id: number, checked: boolean) {
  return run(async () => { replaceCase(await updateTrainingMediaReview(id, checked)) })
}

function knownInviteIds() {
  return new Set(invites.value.map(invite => invite.id))
}
function validInviteIds(ids: number[]) {
  const known = knownInviteIds()
  return [...new Set(ids.filter(id => known.has(id)))]
}
function assignmentDraft(c: TrainingTeacherCase) {
  return assignmentDrafts[c.id] ?? (assignmentDrafts[c.id] = validInviteIds([...(c.assignedInviteIds || [])]))
}
function toggleAssignment(c: TrainingTeacherCase, inviteId: number, checked: boolean) {
  const next = validInviteIds(assignmentDraft(c).filter(id => id !== inviteId))
  if (checked && knownInviteIds().has(inviteId)) next.push(inviteId)
  assignmentDrafts[c.id] = next
  return saveAssignments(c)
}
function sameIds(a: number[], b: number[]) {
  return a.length === b.length && [...a].sort().every((id, index) => id === [...b].sort()[index])
}
function saveAssignments(c: TrainingTeacherCase) {
  return run(async () => { replaceCase(await updateCaseAssignments(c.id, assignmentDraft(c))) })
}

function requestConsent(c: TrainingTeacherCase) {
  return run(async () => {
    const next = await requestTrainingConsent(c.id, ['TEXT', 'MEDIA', 'AI_PROCESSING'])
    replaceCase({ ...c, consentStatus: next.status, consentExpiresAt: next.expiresAt, consentDecidedAt: next.decidedAt })
  })
}

function exportCsv() { return run(downloadTrainingCsv) }

onMounted(async () => {
  captureMounted = true
  window.addEventListener('training-case-focus', handleCaseFocus)
  openReviewFromQuery()
  // The visit list must not wait for the full case library. That library parses
  // every stage, so a hard refresh otherwise holds this panel for many seconds.
  const visits = loadSourceVisits()
  const drafts = loadDraftSummaries()
  await load()
  await drafts
  await visits
  await restoreCaptureFromQuery()
})
onBeforeUnmount(() => {
  captureMounted = false
  window.removeEventListener('training-case-focus', handleCaseFocus)
  if (captureTimer) window.clearTimeout(captureTimer)
})
</script>

<style scoped>
.manage { max-width: 1120px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
.manage > .error { order: 0; }
.draft-bar { order: 1; }
.workspace { order: 2; }
.review-slot { order: 3; scroll-margin-top: 72px; }
.real-capture { order: 4; }
.manage > section.panel:not(.workspace):not(.real-capture) { order: 5; }
.legacy-panel { order: 6; }
.assignment-box { padding: 12px 14px; border: 1px solid var(--border); border-radius: 8px; background: var(--surface-muted, #f7faf8); }
.assignment-head { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; }
.assignment-head strong { display: block; }
.assignment-head .small { display: block; margin-top: 3px; }
.assignment-options { display: flex; flex-wrap: wrap; gap: 8px 16px; margin-top: 10px; }
.assignment-option { display: inline-flex; align-items: center; gap: 6px; color: var(--fg); }
.assignment-option small { color: var(--muted); }
.assignment-warning { margin: 8px 0 0; color: var(--warning, #a16207); }
.live-list, .draft-list { margin-top: 16px; }
.live-list h3, .draft-list h3 { margin: 0; font-size: 16px; }
.live-table { width: 100%; border-collapse: collapse; margin-top: 8px; font-size: 14px; }
.live-table th, .live-table td { text-align: left; padding: 8px 10px; border-bottom: 1px solid var(--border); vertical-align: top; }
.live-table tbody tr:focus { outline: 2px solid var(--accent); outline-offset: -2px; }
.session-create { margin: 10px 0; }
.live-cards { list-style: none; margin: 12px 0 0; padding: 0; display: flex; flex-direction: column; gap: 12px; }
.live-card { border: 1px solid var(--border); border-radius: 10px; padding: 12px 14px; background: var(--surface); }
.live-card:focus { outline: 2px solid var(--accent); outline-offset: 2px; }
.live-card-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.live-card-head .code { margin-right: 8px; }
.live-meta { margin: 4px 0 0; color: var(--muted); font-size: 13px; }
.session-summary { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-top: 10px; }
.summary-label { color: var(--muted); font-size: 12px; }
.session-chip, .muted-chip { display: inline-block; max-width: 16em; padding: 2px 8px; border-radius: 999px; background: var(--surface-muted, #f4f7f5); line-height: 1.4; word-break: break-word; }
.muted-chip { color: var(--muted); }
.session-edit { margin-top: 10px; }
.session-edit summary { cursor: pointer; display: inline-block; font-size: 13px; }
.session-choices { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.session-edit .session-choice { display: inline-flex; flex-direction: row; align-items: center; gap: 8px; width: min(100%, 240px); margin: 0; padding: 8px 10px; border: 1px solid var(--border); border-radius: 8px; background: var(--surface-muted, #f7faf8); color: var(--fg); font-size: 14px; line-height: 1.3; }
.session-edit .session-name { flex: 1; min-width: 0; word-break: break-word; }
.session-edit .session-choice small { color: var(--muted); font-size: 12px; white-space: nowrap; }
.session-code-btn { border: 0; background: none; color: var(--accent); padding: 0; cursor: pointer; font-size: 12px; text-decoration: underline; white-space: nowrap; }
.invite-share { width: 100%; margin-top: 8px; padding: 10px 12px; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); }
.invite-share .share-title { margin: 0 0 6px; font-weight: 600; }
.invite-share p { margin: 0 0 6px; }
.share-link-row { display: flex; gap: 8px; align-items: center; }
.share-link-row input { flex: 1; min-width: 0; }
.retired-list { margin-top: 16px; }
.retired-list summary { cursor: pointer; font-weight: 600; }
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; }
.panel h3 { margin: 0 0 10px; font-size: 16px; }
.panel-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.inline, .grid { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; margin-bottom: 10px; }
.grid label { flex: 1 1 200px; }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
.wide { flex-basis: 100%; }
input, select, textarea { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 14px; background: var(--surface); color: var(--fg); }
textarea { height: auto; padding: 6px 10px; }
input[type=radio], input[type=checkbox] { height: auto; }
button { box-sizing: border-box; height: auto; min-height: 34px; max-width: 100%; padding: 6px 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; line-height: 1.35; white-space: normal; text-align: center; flex: 0 1 auto; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--border); }
.code-once { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); font-size: 14px; }
.code-once strong { font-family: var(--font-mono); font-size: 18px; letter-spacing: 1px; }
.code-once p { margin: 0 0 7px; }
.code-once .share-note { font-size: 12px; color: var(--muted); }
.code-once small { display: block; color: var(--muted); font-size: 11px; line-height: 1.5; }
.share-link-row { display: flex; gap: 8px; margin: 8px 0 5px; }
.share-link-row input { flex: 1; min-width: 0; font: 12px var(--font-mono); }
.case { border-top: 1px solid var(--border); padding-top: 12px; margin-top: 12px; }
.captured-focus { border: 2px solid var(--accent); padding: 12px; border-radius: var(--radius-sm); scroll-margin-top: 72px; }
.case-details { margin-top: 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); overflow: hidden; }
.case-summary { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 9px 12px; cursor: pointer; background: var(--surface-muted, #f7faf8); color: var(--fg); }
.case-summary::marker { color: var(--accent); }
.case-summary .small { margin-left: auto; }
.case-details > :not(summary) { margin-left: 12px; margin-right: 12px; }
.case-details > .assignment-box { margin-left: 0; margin-right: 0; border-radius: 0; border-left: 0; border-right: 0; }
.case-pagination { display: flex; align-items: center; justify-content: center; gap: 10px; margin-top: 16px; }
.case-pagination span { min-width: 180px; text-align: center; font-size: 12px; color: var(--muted); }
.code { font-family: var(--font-mono); font-size: 12px; color: var(--muted); }
.small { font-size: 12px; color: var(--muted); margin: 4px 0; }
.row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; max-width: 100%; }
.consent-box { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 14px; margin: 10px 0; padding: 9px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); font-size: 13px; }
.consent-pending { color: var(--muted); }
.consent-ok { color: var(--success, #21663c); }
.consent-block { color: var(--danger); }
.key-row { padding: 8px 0; border-bottom: 1px dashed var(--border); }
.key-row p { margin: 0 0 6px; font-size: 14px; }
fieldset { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }
fieldset label { flex-direction: row; align-items: center; gap: 4px; }
.reasons { display: flex; flex-wrap: wrap; gap: 8px; }
.key-note { flex: 1 1 260px; }
.sub { margin: 12px 0 4px; font-size: 14px; }
.privacy { margin: 10px 0; padding: 10px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); display: flex; flex-direction: column; gap: 6px; }
.hits { margin: 0; color: var(--danger); font-size: 13px; }
.inline-select { flex-direction: row; align-items: center; gap: 8px; font-size: 13px; }
.confirm { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); font-size: 14px; }
.error { color: var(--danger); margin: 0; }
.success { color: var(--success, #21663c); margin: 8px 0 0; }
.created-notice { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 12px; margin: 10px 0; padding: 12px 14px; border: 1px solid var(--accent); border-radius: var(--radius-sm); background: var(--accent-soft, #eef6ff); color: var(--fg); font-size: 14px; font-weight: 600; }
.created-notice p { margin: 0; }
.created-notice.inline { margin: 8px 0 0; padding: 8px 12px; font-size: 13px; }
.publish-block { color: var(--warning, #9a6700); font-size: 12px; align-self: center; }
.publish-block a, .case-details .small a { margin-left: 6px; color: var(--accent); font-weight: 600; }
.capture-filter { display: flex; gap: 10px; align-items: flex-end; margin: 8px 0 12px; }
.capture-filter label { flex: 1 1 260px; }
.capture-entry-hint { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 10px; margin: 12px 0; padding: 10px 12px; border: 1px solid color-mix(in srgb, var(--accent) 30%, var(--border)); border-radius: var(--radius-sm); background: var(--accent-soft); color: var(--fg); font-size: 13px; line-height: 1.5; }
.capture-entry-hint strong { color: var(--accent); white-space: nowrap; }
.capture-entry-hint a { margin-left: auto; color: var(--accent); font-weight: 600; text-decoration: none; white-space: nowrap; }
.capture-entry-hint a:hover { text-decoration: underline; }
.legacy-panel { padding: 12px 16px; }
.legacy-panel summary { cursor: pointer; color: var(--muted); font-size: 14px; font-weight: 600; }
.legacy-panel summary::marker { color: var(--accent); }
.legacy-panel[open] summary { margin-bottom: 10px; color: var(--fg); }
.legacy-note { color: var(--accent); }
.source-visit { display: grid; grid-template-columns: minmax(180px, 1.6fr) minmax(180px, auto) auto; gap: 8px 12px; align-items: center; padding: 6px 0; border-top: 1px solid var(--border); }
.source-visit.selected { background: var(--surface-muted, #f7faf8); }
.source-main { display: flex; flex-wrap: wrap; align-items: baseline; gap: 4px 8px; min-width: 0; }
.source-main span, .source-main small { color: var(--muted); font-size: 12px; }
.source-progress { display: flex; flex-wrap: wrap; gap: 4px; }
.source-progress span { padding: 1px 6px; border-radius: 999px; font-size: 12px; line-height: 1.6; background: var(--surface-muted, #f7faf8); }
.source-progress .ok { color: var(--success, #21663c); background: #e7f5eb; }
.source-progress .missing { color: var(--warning, #9a6700); background: #fff5d7; }
.source-action { display: flex; flex-direction: row; align-items: center; justify-content: flex-end; gap: 8px; }
.source-action .primary { min-height: 30px; padding: 4px 10px; }
.source-action .small { margin: 0; text-align: right; }
.source-open-visit { color: var(--accent); font-size: 12px; text-decoration: none; }
.source-open-visit:hover { text-decoration: underline; }
.capture-job { margin-top: 12px; padding: 12px; border-radius: var(--radius-sm); background: var(--surface-muted, #f7faf8); }
.capture-job progress { width: 100%; height: 8px; accent-color: var(--accent); }
.capture-timeline { margin: 10px 0 0; padding-left: 20px; font-size: 13px; }
.capture-timeline li { margin: 5px 0; }
.capture-timeline small { color: var(--muted); margin-left: 4px; }
@media (max-width: 720px) { .source-visit { grid-template-columns: 1fr; gap: 8px; } .source-action { align-items: flex-start; } .source-action .small { text-align: left; } .capture-filter { align-items: stretch; flex-direction: column; } .capture-filter label { flex-basis:auto; } .capture-entry-hint { align-items: flex-start; flex-direction: column; } .capture-entry-hint a { margin-left: 0; } .row { flex-wrap:wrap; } }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>

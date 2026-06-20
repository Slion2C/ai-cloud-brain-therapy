<template>
  <div>
    <div class="content-header fade-in">
      <h2>系统配置</h2>
      <p>管理 AI 服务、Mock 模式与系统参数</p>
    </div>

    <!-- AI 服务配置 -->
    <div class="section-card">
      <div class="section-title">AI 服务配置</div>
      <div class="section-body">
        <div class="config-row">
          <div class="config-info">
            <div class="config-label">AI 服务</div>
            <div class="config-desc">启用或禁用 AI 辅助诊疗服务</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="config.aiEnabled" />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="config-row">
          <div class="config-info">
            <div class="config-label">Mock 模式</div>
            <div class="config-desc">启用 Mock 模式后，AI 调用将返回模拟数据而不调用真实模型</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="config.mockEnabled" />
            <span class="toggle-slider"></span>
          </label>
        </div>
      </div>
    </div>

    <!-- 模型服务 -->
    <div class="section-card">
      <div class="section-title">模型服务设置</div>
      <div class="section-body">
        <div class="form-row">
          <div class="form-group">
            <label>模型服务提供方</label>
            <select class="form-control" v-model="config.provider">
              <option value="openai">OpenAI</option>
              <option value="anthropic">Anthropic Claude</option>
              <option value="aliyun">阿里云通义千问</option>
              <option value="baidu">百度文心一言</option>
              <option value="local">本地部署模型</option>
            </select>
          </div>
          <div class="form-group">
            <label>模型服务地址</label>
            <input type="text" class="form-control" v-model="config.endpoint" placeholder="https://api.example.com/v1" />
          </div>
        </div>
        <div class="form-row-3">
          <div class="form-group">
            <label>超时时间 (秒)</label>
            <input type="number" class="form-control" v-model.number="config.timeout" min="5" max="120" />
          </div>
          <div class="form-group">
            <label>重试次数</label>
            <input type="number" class="form-control" v-model.number="config.retryCount" min="0" max="5" />
          </div>
          <div class="form-group">
            <label>高风险阈值 (%)</label>
            <div class="threshold-input">
              <input type="range" min="0" max="100" v-model.number="config.riskThreshold" class="threshold-slider" />
              <span class="threshold-value">{{ config.riskThreshold }}%</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 系统公告 -->
    <div class="section-card">
      <div class="section-title">系统公告</div>
      <div class="section-body">
        <div class="form-group">
          <label>公告内容</label>
          <textarea class="form-control" v-model="config.announcement" placeholder="输入系统公告内容，留空则不显示" rows="3"></textarea>
        </div>
        <div class="config-row" style="border-bottom:0;">
          <div class="config-info">
            <div class="config-label">显示公告</div>
            <div class="config-desc">在医生工作站和患者端顶部显示公告</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="config.showAnnouncement" />
            <span class="toggle-slider"></span>
          </label>
        </div>
      </div>
    </div>

    <!-- Save Button -->
    <div class="save-bar">
      <button class="btn btn-primary btn-lg" @click="saveConfig">保存配置</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive } from 'vue'

const config = reactive({
  aiEnabled: true,
  mockEnabled: false,
  provider: 'openai',
  endpoint: 'https://api.openai.com/v1',
  timeout: 30,
  retryCount: 3,
  riskThreshold: 75,
  announcement: '欢迎使用 AI 智慧云脑诊疗平台。系统将于每周四凌晨 02:00-04:00 进行例行维护。',
  showAnnouncement: true,
})

function saveConfig() {
  // In a real app this would save to backend
  showToast('配置已保存', 'success')
}

function showToast(msg: string, type?: string) {
  const toast = document.getElementById('toast')
  if (toast) {
    toast.textContent = msg
    toast.className = 'toast ' + type + ' show'
    setTimeout(() => { toast.className = 'toast ' + type }, 3000)
  }
}
</script>

<style scoped>
.config-row {
  display: flex; justify-content: space-between; align-items: center;
  padding: 12px 0; border-bottom: 1px solid var(--border);
}
.config-row:last-child { border-bottom: 0; }
.config-info { flex: 1; }
.config-label { font: 500 13px/1 var(--font-body); }
.config-desc { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; max-width: 400px; }

/* Toggle switch */
.toggle { position: relative; display: inline-block; width: 44px; height: 24px; flex-shrink: 0; cursor: pointer; }
.toggle input { opacity: 0; width: 0; height: 0; }
.toggle-slider {
  position: absolute; inset: 0; background: var(--border); border-radius: 12px;
  transition: background 0.2s;
}
.toggle-slider::before {
  content: ''; position: absolute; left: 3px; bottom: 3px;
  width: 18px; height: 18px; background: #fff; border-radius: 50%;
  transition: transform 0.2s;
}
.toggle input:checked + .toggle-slider { background: var(--accent); }
.toggle input:checked + .toggle-slider::before { transform: translateX(20px); }

/* Threshold slider */
.threshold-input { display: flex; align-items: center; gap: 10px; }
.threshold-slider { flex: 1; -webkit-appearance: none; appearance: none; height: 4px; background: var(--border); border-radius: 2px; outline: none; }
.threshold-slider::-webkit-slider-thumb { -webkit-appearance: none; width: 18px; height: 18px; border-radius: 50%; background: var(--accent); cursor: pointer; }
.threshold-value { font: 500 13px/1 var(--font-body); min-width: 40px; color: var(--accent); }

.save-bar { display: flex; justify-content: center; padding: 20px 0 40px; }
</style>

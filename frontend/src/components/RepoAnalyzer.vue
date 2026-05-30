<script setup>
import { ref, nextTick, onUnmounted } from 'vue'

const githubUrl = ref('')
const status = ref('idle') // idle | loading | streaming | done | error
const errorMsg = ref(null)

// 状态栏：当前步骤 + 关键数据摘要
const stepLabel = ref('')
const keyData = ref('')

// 打字机输出的文本
const typewriterText = ref('')
// 结构化报告
const report = ref(null)

let abortController = null
const textRef = ref(null)

const presets = [
  'https://github.com/spring-projects/spring-boot',
  'https://github.com/vuejs/core',
  'https://github.com/facebook/react',
  'https://github.com/tensorflow/tensorflow'
]

onUnmounted(() => abortController?.abort())

async function startAnalysis() {
  if (!githubUrl.value.trim()) return

  status.value = 'loading'
  errorMsg.value = null
  report.value = null
  typewriterText.value = ''
  stepLabel.value = '正在连接...'
  keyData.value = ''

  abortController = new AbortController()

  try {
    const res = await fetch('/api/repos/analyze', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Accept': 'text/event-stream' },
      body: JSON.stringify({ githubUrl: githubUrl.value.trim() }),
      signal: abortController.signal
    })

    if (!res.ok) {
      const err = await res.json().catch(() => ({}))
      errorMsg.value = err.message || `请求失败 (${res.status})`
      status.value = 'error'
      return
    }

    status.value = 'streaming'
    const reader = res.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    let fullText = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break

      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split('\n')
      buffer = lines.pop() || ''

      for (const line of lines) {
        if (!line.startsWith('data:')) continue
        const chunk = line.slice(5).trim()
        if (!chunk) continue

        fullText += chunk

        // 检测当前步骤
        detectStep(fullText)

        // 过滤并提取干净文本用于打字机展示
        updateDisplay(fullText)
      }
    }

    // 流结束
    status.value = 'done'
    stepLabel.value = ''
    // 尝试提取 JSON 报告
    extractReport(fullText)

  } catch (e) {
    if (e.name !== 'AbortError') {
      errorMsg.value = e.message
      status.value = 'error'
    }
  }
}

// 从 Agent 输出中检测当前步骤和关键数据
function detectStep(text) {
  if (text.includes('仓库不存在')) {
    stepLabel.value = '仓库不存在'
    return
  }
  if (text.includes('getLanguages') || text.includes('语言')) {
    stepLabel.value = '正在分析技术栈...'
  } else if (text.includes('getReadme') || text.includes('文档') || text.includes('README')) {
    stepLabel.value = '正在评估文档质量...'
  } else if (text.includes('getRepoInfo') || text.includes('Star')) {
    stepLabel.value = '正在获取仓库信息...'
  }

  // 提取关键数据
  const starMatch = text.match(/Star[ 数]?[：:]\s*([\d,]+)/)
  const forkMatch = text.match(/Fork[ 数]?[：:]\s*([\d,]+)/)
  const langMatch = text.match(/(\d+)种语言/)
  if (starMatch && forkMatch) {
    keyData.value = `${starMatch[1]} Stars · ${forkMatch[1]} Forks`
  } else if (langMatch) {
    keyData.value = `${langMatch[1]} 种语言`
  }
}

// 过滤原始工具输出，只保留 Agent 的自然语言分析
function updateDisplay(raw) {
  let clean = raw

  // 去掉工具返回的原始数据块（以 === 开头和结尾的块）
  clean = clean.replace(/===[\s\S]*?===\n?/g, '')

  // 去掉 [ERROR] 行
  clean = clean.replace(/\[ERROR\][^\n]*\n?/g, '')

  // 去掉工具调用相关的内部术语行
  clean = clean.replace(/^(Thought|Action|Observation|工具调用|Calling tool)[\s:：].*$/gm, '')

  // 去掉 "首先，我需要" / "让我先" 等内部独白（太像机器人）
  // 保留实质分析内容

  // 去掉连续的多个空行
  clean = clean.replace(/\n{3,}/g, '\n\n').trim()

  typewriterText.value = clean

  // 自动滚动
  nextTick(() => {
    if (textRef.value) {
      textRef.value.scrollTop = textRef.value.scrollHeight
    }
  })
}

// 从完整文本中提取 JSON 报告
function extractReport(text) {
  // 先找 ```json ... ``` 包裹的
  let m = text.match(/```json\s*([\s\S]*?)```/)
  if (!m) {
    // 再找裸 JSON（包含七个维度的完整结构）
    m = text.match(/\{[\s\S]*"summary"[\s\S]*"recommendations"[\s\S]*\}/)
  }
  if (m) {
    try {
      report.value = JSON.parse(m[1] || m[0])
    } catch {
      // 忽略解析失败
    }
  }
}

function clearAll() {
  abortController?.abort()
  status.value = 'idle'
  typewriterText.value = ''
  report.value = null
  errorMsg.value = null
  stepLabel.value = ''
  keyData.value = ''
  githubUrl.value = ''
}
</script>

<template>
  <div class="app">
    <!-- 头部 + 输入 -->
    <header class="hero">
      <h1>🔍 GitHub 仓库分析</h1>
      <p>输入仓库地址，AI 智能体自动分析并生成报告</p>

      <div class="input-bar">
        <input v-model="githubUrl" type="text" placeholder="https://github.com/spring-projects/spring-boot"
               :disabled="status === 'loading' || status === 'streaming'" @keydown.enter="startAnalysis" />
        <button class="btn-primary" @click="startAnalysis"
                :disabled="(status === 'loading' || status === 'streaming') || !githubUrl.trim()">
          {{ status === 'loading' || status === 'streaming' ? '分析中...' : '开始分析' }}
        </button>
        <button class="btn-ghost" @click="clearAll" :disabled="status === 'loading' || status === 'streaming'">清空</button>
      </div>

      <div class="presets">
        <span>快速体验：</span>
        <button v-for="url in presets" :key="url" @click="githubUrl = url"
                :disabled="status === 'loading' || status === 'streaming'" class="preset-chip">
          {{ url.split('/').slice(-2).join('/') }}
        </button>
      </div>
    </header>

    <!-- 状态栏 -->
    <div v-if="status === 'loading' || status === 'streaming'" class="status-bar">
      <span class="spinner"></span>
      <span class="step-text">{{ stepLabel }}</span>
      <span v-if="keyData" class="key-data">{{ keyData }}</span>
    </div>

    <!-- 错误 -->
    <div v-if="status === 'error'" class="error-toast">
      <span>❌ {{ errorMsg }}</span>
      <button @click="status = 'idle'; errorMsg = null">✕</button>
    </div>

    <!-- 打字机文本区 -->
    <div v-if="typewriterText" class="typewriter-box" :class="{ done: status === 'done' }">
      <div class="typewriter-header">
        {{ status === 'done' ? '✅ 分析完成' : '⏳ 实时分析中...' }}
      </div>
      <div ref="textRef" class="typewriter-text">{{ typewriterText }}</div>
    </div>

    <!-- 空状态 -->
    <div v-if="status === 'idle'" class="empty-state">
      <span>🔍</span>
      <p>输入 GitHub 仓库地址开始分析</p>
    </div>

    <!-- 结构化报告卡片 -->
    <div v-if="report" class="report-grid">
      <section class="card full">
        <h3>📋 项目概况</h3>
        <div class="meta-row">
          <span v-if="report.summary?.fullName" class="meta"><b>名称</b> {{ report.summary.fullName }}</span>
          <span v-if="report.summary?.license" class="meta lic"><b>协议</b> {{ report.summary.license }}</span>
          <span v-if="report.summary?.createdAt" class="meta"><b>创建</b> {{ report.summary.createdAt }}</span>
          <span v-if="report.summary?.updatedAt" class="meta"><b>更新</b> {{ report.summary.updatedAt }}</span>
        </div>
        <p v-if="report.summary?.description" class="desc">{{ report.summary.description }}</p>
      </section>

      <section class="card">
        <h3>🔥 社区热度</h3>
        <div class="stats">
          <div><b>{{ (report.communityAnalysis?.stars || 0).toLocaleString() }}</b><span>Stars</span></div>
          <div><b>{{ (report.communityAnalysis?.forks || 0).toLocaleString() }}</b><span>Forks</span></div>
          <div><b>{{ (report.communityAnalysis?.watchers || 0).toLocaleString() }}</b><span>Watchers</span></div>
          <div><b>{{ (report.communityAnalysis?.openIssues || 0).toLocaleString() }}</b><span>Issues</span></div>
        </div>
      </section>

      <section class="card">
        <h3>🛠 技术栈</h3>
        <div class="lang-tags" v-if="report.techStackAnalysis?.languages?.length">
          <span v-for="l in report.techStackAnalysis.languages" :key="l" class="lang-tag">{{ l }}</span>
        </div>
      </section>

      <section class="card">
        <h3>📖 文档</h3>
        <p v-if="report.readmeQualityAnalysis?.hasReadme === false" class="warn">⚠ 未提供 README</p>
        <p v-if="report.readmeQualityAnalysis?.interpretation" class="desc">{{ report.readmeQualityAnalysis.interpretation }}</p>
      </section>

      <section class="card">
        <h3>📈 活跃度</h3>
        <p v-if="report.activityAnalysis?.interpretation" class="desc">{{ report.activityAnalysis.interpretation }}</p>
      </section>

      <section class="card">
        <h3>🎯 适用场景</h3>
        <ul v-if="report.applicableScenarios?.scenarios?.length" class="sc-list">
          <li v-for="s in report.applicableScenarios.scenarios" :key="s">{{ s }}</li>
        </ul>
      </section>

      <section class="card full">
        <h3>💡 建议</h3>
        <div class="rec-grid">
          <div><h4>📚 学习</h4><p>{{ report.recommendations?.forLearning }}</p></div>
          <div><h4>🚀 生产</h4><p>{{ report.recommendations?.forProduction }}</p></div>
        </div>
      </section>

      <!-- 评分 -->
      <section v-if="report.scoring" class="card full scoring-card">
        <h3>⭐ 综合评分</h3>
        <div class="overall-score">
          <span class="big-score">{{ report.scoring.overall }}</span>
          <span class="out-of">/ 10</span>
        </div>
        <div class="score-bars">
          <div v-for="c in report.scoring.criteria" :key="c.name" class="score-row">
            <span class="score-name">{{ c.name }}</span>
            <div class="score-bar-track">
              <div class="score-bar-fill" :style="{ width: (c.score / c.maxScore * 100) + '%' }"></div>
            </div>
            <span class="score-num">{{ c.score }}</span>
            <span class="score-reason">{{ c.reason }}</span>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
* { box-sizing: border-box; }
.app { max-width: 800px; margin: 0 auto; padding: 40px 20px; min-height: 100vh; }

/* Hero */
.hero { text-align: center; margin-bottom: 28px; }
.hero h1 { font-size: 28px; font-weight: 700; color: #e6edf3; margin-bottom: 6px; }
.hero p { color: #8b949e; font-size: 14px; margin-bottom: 18px; }

.input-bar { display: flex; gap: 10px; max-width: 600px; margin: 0 auto; }
.input-bar input {
  flex: 1; padding: 10px 15px; background: #0d1117; border: 1px solid #30363d;
  border-radius: 8px; color: #c9d1d9; font-size: 14px; outline: none;
}
.input-bar input:focus { border-color: #58a6ff; }
.input-bar input:disabled { opacity: .5; }

.btn-primary {
  padding: 10px 20px; background: #238636; border: none; border-radius: 8px;
  color: #fff; font-size: 14px; font-weight: 600; cursor: pointer; white-space: nowrap;
}
.btn-primary:hover:not(:disabled) { background: #2ea043; }
.btn-primary:disabled { background: #21262d; color: #484f58; cursor: not-allowed; }
.btn-ghost {
  padding: 10px 14px; background: transparent; border: 1px solid #30363d;
  border-radius: 8px; color: #8b949e; font-size: 14px; cursor: pointer;
}
.btn-ghost:hover { background: #161b22; color: #c9d1d9; }

.presets { margin-top: 10px; font-size: 13px; color: #8b949e; display: flex; align-items: center; justify-content: center; gap: 8px; flex-wrap: wrap; }
.preset-chip { padding: 3px 10px; background: #161b22; border: 1px solid #30363d; border-radius: 14px; color: #58a6ff; font-size: 12px; cursor: pointer; }
.preset-chip:hover:not(:disabled) { border-color: #58a6ff; background: #1f2937; }

/* 状态栏 */
.status-bar {
  display: flex; align-items: center; gap: 10px;
  max-width: 600px; margin: 0 auto 20px; padding: 10px 16px;
  background: #161b22; border: 1px solid #30363d; border-radius: 8px; font-size: 14px; color: #c9d1d9;
}
.spinner {
  width: 18px; height: 18px; border: 2px solid #30363d; border-top-color: #58a6ff;
  border-radius: 50%; animation: spin .7s linear infinite; flex-shrink: 0;
}
@keyframes spin { to { transform: rotate(360deg); } }
.step-text { color: #e6edf3; }
.key-data { margin-left: auto; font-size: 12px; color: #58a6ff; }

/* 错误 */
.error-toast {
  display: flex; align-items: center; gap: 10px; padding: 12px 16px;
  background: #490202; border: 1px solid #f85149; border-radius: 8px; color: #f85149;
  max-width: 600px; margin: 0 auto 20px; font-size: 14px;
}
.error-toast button { margin-left: auto; background: none; border: none; color: #f85149; cursor: pointer; font-size: 16px; }

/* 打字机文本区 */
.typewriter-box {
  max-width: 700px; margin: 0 auto 24px;
  background: #161b22; border: 1px solid #30363d; border-radius: 10px; overflow: hidden;
}
.typewriter-box.done { border-color: #3fb950; }
.typewriter-header {
  padding: 8px 16px; background: #1c2129; border-bottom: 1px solid #30363d;
  font-size: 13px; color: #8b949e;
}
.done .typewriter-header { color: #3fb950; }
.typewriter-text {
  padding: 18px 20px; font-size: 14px; line-height: 1.85; color: #c9d1d9;
  max-height: 50vh; overflow-y: auto; white-space: pre-wrap; word-break: break-word;
}

/* 空状态 */
.empty-state { text-align: center; padding: 80px 20px; color: #484f58; }
.empty-state span { font-size: 40px; display: block; margin-bottom: 12px; }
.empty-state p { font-size: 14px; }

/* 报告卡片 */
.report-grid {
  max-width: 800px; margin: 0 auto;
  display: grid; grid-template-columns: 1fr 1fr; gap: 12px;
}
.card.full { grid-column: 1 / -1; }
.card {
  background: #161b22; border: 1px solid #30363d; border-radius: 10px; padding: 16px;
}
.card h3 { font-size: 14px; color: #e6edf3; margin: 0 0 10px; }

.meta-row { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 8px; }
.meta { padding: 4px 10px; background: #0d1117; border-radius: 5px; font-size: 12px; color: #c9d1d9; }
.meta b { color: #8b949e; margin-right: 4px; }
.meta.lic { color: #7ee787; }

.stats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; }
.stats div { text-align: center; padding: 10px 4px; background: #0d1117; border-radius: 6px; }
.stats b { display: block; font-size: 18px; color: #58a6ff; }
.stats span { font-size: 11px; color: #8b949e; }

.lang-tags { display: flex; flex-wrap: wrap; gap: 5px; }
.lang-tag { padding: 3px 8px; background: #1f2937; border: 1px solid #30363d; border-radius: 8px; font-size: 12px; color: #7ee787; }

.desc { font-size: 13px; line-height: 1.7; color: #8b949e; margin-top: 6px; }
.warn { color: #d29922; font-size: 13px; }

.sc-list { padding-left: 16px; margin: 0; }
.sc-list li { font-size: 13px; color: #c9d1d9; margin-bottom: 3px; }

.rec-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.rec-grid div { padding: 12px; background: #0d1117; border-radius: 8px; }
.rec-grid h4 { font-size: 13px; color: #e6edf3; margin: 0 0 5px; }
.rec-grid p { font-size: 13px; color: #8b949e; line-height: 1.7; margin: 0; }

/* 评分 */
.scoring-card { text-align: center; }
.overall-score { margin: 12px 0 20px; }
.big-score { font-size: 48px; font-weight: 800; color: #58a6ff; }
.out-of { font-size: 18px; color: #8b949e; margin-left: 4px; }
.score-bars { display: flex; flex-direction: column; gap: 10px; text-align: left; }
.score-row { display: grid; grid-template-columns: 100px 1fr 36px; grid-template-rows: auto auto; gap: 2px 8px; align-items: center; }
.score-name { font-size: 13px; color: #c9d1d9; font-weight: 500; }
.score-bar-track { height: 8px; background: #21262d; border-radius: 4px; overflow: hidden; }
.score-bar-fill { height: 100%; background: linear-gradient(90deg, #3fb950, #58a6ff); border-radius: 4px; transition: width 0.8s ease; }
.score-num { font-size: 15px; font-weight: 700; color: #e6edf3; }
.score-reason { grid-column: 1 / -1; font-size: 12px; color: #8b949e; line-height: 1.5; padding-left: 2px; }

@media (max-width: 600px) {
  .report-grid, .rec-grid, .stats { grid-template-columns: 1fr 1fr; }
  .input-bar { flex-direction: column; }
  .meta-row { flex-direction: column; }
}
</style>

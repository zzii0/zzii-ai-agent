<template>
  <div class="chat-container">
    <div class="chat-messages" ref="messagesContainer" @click="onMessagesClick">
      <div v-for="(msg, index) in messages" :key="index" class="message-wrapper">
        <div v-if="!msg.isUser"
             class="message ai-message"
             :class="[msg.type]">
          <div class="avatar ai-avatar">
            <AiAvatarFallback :type="aiType" />
          </div>
          <div class="message-bubble">
            <div v-if="msg.type === 'ai-thought'" class="thought-container">
              <div class="thought-header" @click="toggleThought(index)">
                <span class="thought-icon">{{ expandedThoughts[index] ? '▼' : '▶' }}</span>
                <span class="thought-label">💭 AI 思考过程</span>
              </div>
              <div v-show="expandedThoughts[index]" class="thought-content" v-html="safeAiHtml(msg.content)"></div>
            </div>

            <div v-else-if="msg.type === 'ai-step'" class="step-container">
              <div class="step-header">
                <span class="step-icon">⚙️</span>
                <span class="step-label">执行步骤</span>
              </div>
              <div class="step-content" v-html="safeAiHtml(msg.content)"></div>
            </div>

            <div v-else-if="msg.type === 'ai-tool'" class="tool-container">
              <div class="tool-header">
                <span class="tool-icon">🔧</span>
                <span class="tool-label">调用工具</span>
              </div>
              <div class="tool-content" v-html="safeAiHtml(msg.content)"></div>
            </div>

            <div v-else-if="msg.type === 'ai-question'" class="question-container">
              <div class="question-icon">❓</div>
              <div class="question-content" v-html="safeAiHtml(msg.content)"></div>
            </div>

            <div v-else-if="msg.type === 'ai-system'" class="system-message">
              <span class="system-icon">ℹ️</span>
              <span v-html="safeAiHtml(msg.content)"></span>
            </div>

            <div v-else-if="msg.type === 'ai-error'" class="error-container">
              <div class="error-header">
                <span class="error-icon">⚠️</span>
                <span class="error-label">安全警告</span>
              </div>
              <div class="error-content" v-html="safeAiHtml(msg.content)"></div>
            </div>

            <div v-else class="message-content" v-html="safeAiHtml(msg.content)"></div>

            <div class="message-time">{{ formatTime(msg.time) }}</div>
          </div>
        </div>

        <div v-else class="message user-message" :class="[msg.type]">
          <div class="message-bubble" :class="{'user-message-error': msg.type === 'user-message-error'}">
            <div class="message-content" v-text="msg.content"></div>
            <div class="message-time">{{ formatTime(msg.time) }}</div>
          </div>
          <div class="avatar user-avatar">
            <div class="avatar-placeholder">我</div>
          </div>
        </div>
      </div>

      <div v-if="waitingForUser" class="user-input-overlay">
        <div class="input-prompt-card">
          <div class="prompt-icon">💬</div>
          <div class="prompt-text">智能体正在等待你的回答...</div>
          <div class="inline-input-container">
            <textarea
                v-model="answerInput"
                @keydown.enter.prevent="submitAnswer"
                placeholder="请输入你的回答..."
                class="answer-input"
                rows="2"
            ></textarea>
            <button
                @click="submitAnswer"
                class="submit-answer-button"
                :disabled="!answerInput.trim()"
            >提交</button>
          </div>
        </div>
      </div>
    </div>

    <div class="chat-input-container">
      <div class="chat-input">
        <textarea
            v-model="inputMessage"
            @keydown.enter.prevent="sendMessage"
            placeholder="请输入消息..."
            class="input-box"
            :disabled="connectionStatus === 'connecting' || waitingForUser"
        ></textarea>
        <button
            v-if="isGenerating"
            @click="stopChat"
            class="stop-button"
        >停止</button>
        <button
            v-else
            @click="sendMessage"
            class="send-button"
            :disabled="connectionStatus === 'connecting' || !inputMessage.trim() || waitingForUser"
        >发送</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, nextTick, watch } from 'vue'
import AiAvatarFallback from './AiAvatarFallback.vue'
import { toSafeAiHtml } from '../utils/safeHtml'
import { downloadProtectedFile } from '../api'

const safeAiHtml = (content) => toSafeAiHtml(content)

const props = defineProps({
  messages: {
    type: Array,
    default: () => []
  },
  connectionStatus: {
    type: String,
    default: 'disconnected'
  },
  aiType: {
    type: String,
    default: 'default'
  },
  waitingForUser: {
    type: Boolean,
    default: false
  },
  isGenerating: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['send-message', 'submit-answer', 'stop-chat'])

const inputMessage = ref('')
const answerInput = ref('')
const messagesContainer = ref(null)
const expandedThoughts = ref({})

const toggleThought = (index) => {
  expandedThoughts.value[index] = !expandedThoughts.value[index]
}

const sendMessage = () => {
  if (!inputMessage.value.trim()) return

  emit('send-message', inputMessage.value)
  inputMessage.value = ''
}

const stopChat = () => {
  emit('stop-chat')
}

const submitAnswer = () => {
  if (!answerInput.value.trim()) return

  emit('submit-answer', answerInput.value)
  answerInput.value = ''
}

const formatTime = (timestamp) => {
  const date = new Date(timestamp)
  return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

const onMessagesClick = async (event) => {
  const link = event.target.closest('a.file-download-link[data-file-path]')
  if (!link || !messagesContainer.value?.contains(link)) return

  event.preventDefault()
  const filePath = link.getAttribute('data-file-path')
  if (!filePath) return

  try {
    await downloadProtectedFile(filePath)
  } catch (error) {
    console.error('文件下载失败:', error)
    window.alert(error?.message || '文件下载失败，请稍后重试')
  }
}

const scrollToBottom = async () => {
  await nextTick()
  if (messagesContainer.value) {
    messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
  }
}

watch(() => props.messages.length, () => {
  scrollToBottom()
})

watch(() => props.messages.map(m => m.content).join(''), () => {
  scrollToBottom()
})

watch(() => props.waitingForUser, (newValue) => {
  if (newValue) {
    scrollToBottom()
    setTimeout(() => {
      const inputElement = document.querySelector('.answer-input')
      if (inputElement) {
        inputElement.focus()
      }
    }, 100)
  }
})

onMounted(() => {
  scrollToBottom()
})
</script>

<style scoped>
.chat-container {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: calc(100vh - 56px);
  background-color: #f5f5f5;
  border-radius: 8px;
  overflow: hidden;
  position: relative;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  padding-bottom: 80px;
  display: flex;
  flex-direction: column;
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 72px;
}

.message-wrapper {
  margin-bottom: 16px;
  display: flex;
  flex-direction: column;
  width: 100%;
}

.message {
  display: flex;
  align-items: flex-start;
  max-width: 85%;
  margin-bottom: 8px;
}

.user-message {
  margin-left: auto;
  flex-direction: row;
}

.ai-message {
  margin-right: auto;
}

.avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-avatar {
  margin-left: 8px;
}

.ai-avatar {
  margin-right: 8px;
}

.avatar-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #007bff;
  color: white;
  font-weight: bold;
}

.message-bubble {
  padding: 12px;
  border-radius: 18px;
  position: relative;
  word-wrap: break-word;
  min-width: 100px;
}

.user-message .message-bubble {
  background-color: #007bff;
  color: white;
  border-bottom-right-radius: 4px;
  text-align: left;
}

.ai-message .message-bubble {
  background-color: #ffffff;
  color: #333;
  border-bottom-left-radius: 4px;
  text-align: left;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}

.message-content {
  font-size: 16px;
  line-height: 1.6;
  white-space: pre-wrap;
}

.message-content a {
  color: #007bff;
  text-decoration: none;
  border-bottom: 1px solid #007bff;
}

.message-content a:hover {
  color: #0056b3;
  border-bottom-color: #0056b3;
}

.file-download-link {
  display: inline-flex;
  align-items: center;
  padding: 8px 16px;
  background-color: #4CAF50;
  color: white;
  text-decoration: none;
  border-radius: 4px;
  font-weight: 500;
  transition: all 0.3s;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
  margin: 8px 0;
  cursor: pointer;
}

.file-download-link:hover {
  background-color: #45a049;
  box-shadow: 0 4px 8px rgba(0, 0, 0, 0.2);
  transform: translateY(-1px);
}

.file-download-link.pdf-file {
  background-color: #f44336;
}

.file-download-link.pdf-file:hover {
  background-color: #da190b;
}

.message-time {
  font-size: 12px;
  opacity: 0.6;
  margin-top: 6px;
  text-align: right;
}

/* 思考内容样式 */
.thought-container {
  background: linear-gradient(135deg, #fff9e6 0%, #fff3cd 100%);
  border-left: 4px solid #ffc107;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 8px;
}

.thought-header {
  display: flex;
  align-items: center;
  cursor: pointer;
  user-select: none;
  padding: 4px 0;
  transition: opacity 0.2s;
}

.thought-header:hover {
  opacity: 0.8;
}

.thought-icon {
  font-size: 12px;
  margin-right: 8px;
  color: #856404;
}

.thought-label {
  font-size: 14px;
  font-weight: 600;
  color: #856404;
}

.thought-content {
  margin-top: 8px;
  padding: 8px;
  background-color: rgba(255, 255, 255, 0.6);
  border-radius: 6px;
  font-size: 14px;
  line-height: 1.6;
  color: #5c4b00;
  font-style: italic;
}

/* 步骤信息样式 */
.step-container {
  background: linear-gradient(135deg, #e3f2fd 0%, #bbdefb 100%);
  border-left: 4px solid #2196f3;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 8px;
}

.step-header {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
}

.step-icon {
  font-size: 16px;
  margin-right: 8px;
}

.step-label {
  font-size: 14px;
  font-weight: 600;
  color: #1565c0;
}

.step-content {
  font-size: 14px;
  line-height: 1.6;
  color: #0d47a1;
}

/* 工具调用样式 */
.tool-container {
  background: linear-gradient(135deg, #f3e5f5 0%, #e1bee7 100%);
  border-left: 4px solid #9c27b0;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 8px;
}

.tool-header {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
}

.tool-icon {
  font-size: 16px;
  margin-right: 8px;
}

.tool-label {
  font-size: 14px;
  font-weight: 600;
  color: #7b1fa2;
}

.tool-content {
  font-size: 14px;
  line-height: 1.6;
  color: #6a1b9a;
  font-family: 'Courier New', monospace;
}

/* 问题样式 */
.question-container {
  background: linear-gradient(135deg, #ffebee 0%, #ffcdd2 100%);
  border-left: 4px solid #f44336;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 8px;
  display: flex;
  align-items: flex-start;
}

.question-icon {
  font-size: 20px;
  margin-right: 10px;
  flex-shrink: 0;
}

.question-content {
  font-size: 15px;
  line-height: 1.6;
  color: #c62828;
  font-weight: 500;
}

/* 系统消息样式 */
.system-message {
  display: flex;
  align-items: center;
  padding: 8px 12px;
  background-color: #f5f5f5;
  border-radius: 6px;
  font-size: 13px;
  color: #666;
  margin-bottom: 8px;
}

.system-icon {
  margin-right: 6px;
  font-size: 14px;
}

.chat-input-container {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  background-color: white;
  border-top: 1px solid #e0e0e0;
  z-index: 100;
  height: 72px;
  box-shadow: 0 -2px 10px rgba(0, 0, 0, 0.05);
}

.chat-input {
  display: flex;
  padding: 16px;
  height: 100%;
  box-sizing: border-box;
  align-items: center;
}

.input-box {
  flex-grow: 1;
  border: 1px solid #ddd;
  border-radius: 20px;
  padding: 10px 16px;
  font-size: 16px;
  resize: none;
  min-height: 20px;
  max-height: 40px;
  outline: none;
  transition: border-color 0.3s;
  overflow-y: auto;
  scrollbar-width: none;
  -ms-overflow-style: none;
}

.input-box::-webkit-scrollbar {
  display: none;
}

.input-box:focus {
  border-color: #007bff;
}

.send-button {
  margin-left: 12px;
  background-color: #007bff;
  color: white;
  border: none;
  border-radius: 20px;
  padding: 0 20px;
  font-size: 16px;
  cursor: pointer;
  transition: background-color 0.3s;
  height: 40px;
  align-self: center;
}

.send-button:hover:not(:disabled) {
  background-color: #0069d9;
}

.typing-indicator {
  display: inline-block;
  animation: blink 0.7s infinite;
  margin-left: 2px;
}

@keyframes blink {
  0% { opacity: 0; }
  50% { opacity: 1; }
  100% { opacity: 0; }
}

.input-box:disabled, .send-button:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.user-input-overlay {
  position: sticky;
  bottom: 0;
  margin-top: 16px;
  display: flex;
  justify-content: center;
  animation: slideUp 0.3s ease-out;
}

@keyframes slideUp {
  from {
    transform: translateY(20px);
    opacity: 0;
  }
  to {
    transform: translateY(0);
    opacity: 1;
  }
}

.input-prompt-card {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-radius: 16px;
  padding: 20px;
  box-shadow: 0 8px 24px rgba(102, 126, 234, 0.3);
  max-width: 90%;
  width: 100%;
  color: white;
}

.prompt-icon {
  font-size: 32px;
  text-align: center;
  margin-bottom: 8px;
}

.prompt-text {
  font-size: 16px;
  font-weight: 500;
  text-align: center;
  margin-bottom: 16px;
  opacity: 0.95;
}

.inline-input-container {
  display: flex;
  gap: 10px;
  align-items: flex-end;
}

.answer-input {
  flex: 1;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-radius: 12px;
  padding: 10px 14px;
  font-size: 15px;
  resize: none;
  background-color: rgba(255, 255, 255, 0.15);
  color: white;
  outline: none;
  transition: all 0.3s;
  min-height: 44px;
  max-height: 88px;
  font-family: inherit;
}

.answer-input::placeholder {
  color: rgba(255, 255, 255, 0.6);
}

.answer-input:focus {
  border-color: rgba(255, 255, 255, 0.6);
  background-color: rgba(255, 255, 255, 0.25);
}

.submit-answer-button {
  background-color: white;
  color: #667eea;
  border: none;
  border-radius: 12px;
  padding: 10px 20px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.3s;
  height: 44px;
  white-space: nowrap;
}

.submit-answer-button:hover:not(:disabled) {
  background-color: rgba(255, 255, 255, 0.9);
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
}

.submit-answer-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

@media (max-width: 768px) {
  .message {
    max-width: 95%;
  }

  .message-content {
    font-size: 15px;
  }

  .chat-input {
    padding: 12px;
  }

  .input-box {
    padding: 8px 12px;
  }

  .send-button {
    padding: 0 15px;
    font-size: 14px;
  }

  .input-prompt-card {
    padding: 16px;
  }

  .prompt-icon {
    font-size: 28px;
  }

  .prompt-text {
    font-size: 14px;
  }
}

@media (max-width: 480px) {
  .avatar {
    width: 32px;
    height: 32px;
  }

  .message-bubble {
    padding: 10px;
  }

  .message-content {
    font-size: 14px;
  }

  .chat-input-container {
    height: 64px;
  }

  .chat-messages {
    bottom: 64px;
  }

  .inline-input-container {
    flex-direction: column;
  }

  .submit-answer-button {
    width: 100%;
    height: 40px;
  }
}

.ai-answer {
  animation: fadeIn 0.3s ease-in-out;
}

.ai-final {
}

.ai-error {
  opacity: 0.7;
}

.user-question {
}

.ai-message + .ai-message {
  margin-top: 4px;
}

.ai-message + .ai-message .avatar {
  visibility: hidden;
}

.ai-message + .ai-message .message-bubble {
  border-top-left-radius: 10px;
}

@keyframes fadeIn {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.stop-button {
  margin-left: 12px;
  background-color: #f44336;
  color: white;
  border: none;
  border-radius: 20px;
  padding: 0 20px;
  font-size: 16px;
  cursor: pointer;
  transition: background-color 0.3s;
  height: 40px;
  align-self: center;
}

.stop-button:hover {
  background-color: #da190b;
}

/* 错误消息样式 */
.error-container {
  background: linear-gradient(135deg, #ffebee 0%, #ffcdd2 100%);
  border-left: 4px solid #f44336;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 8px;
  display: flex;
  align-items: flex-start;
}

.error-header {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
  flex-shrink: 0;
}

.error-icon {
  font-size: 16px;
  margin-right: 8px;
}

.error-label {
  font-size: 14px;
  font-weight: 600;
  color: #c62828;
}

.error-content {
  font-size: 14px;
  line-height: 1.6;
  color: #c62828;
  flex: 1;
  padding-left: 28px;
}

/* 输入错误消息样式 */
.user-message-error .message-bubble {
  background-color: #f44336;
  color: white;
}

/* 速率限制错误样式 */
.ai-error-rate-limit {
  background: linear-gradient(135deg, #fff3e0 0%, #ffe0b2 100%);
  border-left: 4px solid #ff9800;
}

/* 提示词注入错误样式 */
.ai-error-injection {
  background: linear-gradient(135deg, #ffebee 0%, #ffcdd2 100%);
  border-left: 4px solid #f44336;
}

/* 安全检查错误样式 */
.ai-error-security {
  background: linear-gradient(135deg, #e0f2f1 0%, #b2dfdb 100%);
  border-left: 4px solid #009688;
}
</style>

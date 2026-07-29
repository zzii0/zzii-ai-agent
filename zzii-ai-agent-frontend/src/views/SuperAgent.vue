<template>
  <div class="super-agent-container">
    <div class="header">
      <div class="back-button" @click="goBack">返回</div>
      <h1 class="title">AI超级智能体</h1>
      <div class="chat-id">会话ID: {{ chatId }}</div>
    </div>

    <div class="content-wrapper">
      <div class="chat-area">
        <ChatRoom
            :messages="messages"
            :connection-status="connectionStatus"
            :waiting-for-user="waitingForUser"
            :is-generating="isGenerating"
            ai-type="super"
            @send-message="sendMessage"
            @submit-answer="submitAnswer"
            @stop-chat="stopChat"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import {ref, onMounted, onBeforeUnmount} from 'vue'
import {useRouter} from 'vue-router'
import {useHead} from '@vueuse/head'
import ChatRoom from '../components/ChatRoom.vue'
import {chatWithManus, submitUserAnswer, stopChat as apiStopChat} from '../api'
import { generateChatId } from '../utils/chat'
import { ManusFrameType, parseManusSseFrame } from '../utils/manusProtocol'

useHead({
  title: 'AI超级智能体 - zziiAI超级智能体应用平台',
  meta: [
    {
      name: 'description',
      content: 'AI超级智能体是zziiAI超级智能体应用平台的全能助手，能解答各类专业问题，提供精准建议和解决方案'
    },
    {
      name: 'keywords',
      content: 'AI超级智能体,智能助手,专业问答,AI问答,专业建议,zzii,AI智能体'
    }
  ]
})

const router = useRouter()
const messages = ref([])
const chatId = ref('')
const connectionStatus = ref('disconnected')
const waitingForUser = ref(false)
const currentSessionId = ref(null)
const isGenerating = ref(false)
let sseConnection = null

const addMessage = (content, isUser, type = '') => {
  // 存原始文本；HTML 转义与安全下载链接在 ChatRoom 渲染时处理
  messages.value.push({
    content: content ?? '',
    isUser,
    type,
    time: new Date().getTime()
  })
}

const closeSse = () => {
  if (sseConnection) {
    sseConnection.close()
    sseConnection = null
  }
}

const markIdle = () => {
  waitingForUser.value = false
  isGenerating.value = false
  connectionStatus.value = 'disconnected'
}

const sendMessage = (message) => {
  addMessage(message, true, 'user-question')
  closeSse()

  connectionStatus.value = 'connecting'
  waitingForUser.value = false
  isGenerating.value = true

  let messageBuffer = []
  let lastBubbleTime = Date.now()
  let isFirstResponse = true

  const chineseEndPunctuation = ['。', '！', '？', '…']
  const minBubbleInterval = 800

  const createBubble = (content, type = 'ai-answer') => {
    if (!content.trim()) return

    const now = Date.now()
    const timeSinceLastBubble = now - lastBubbleTime

    if (isFirstResponse) {
      addMessage(content, false, type)
      isFirstResponse = false
    } else if (timeSinceLastBubble < minBubbleInterval) {
      setTimeout(() => {
        addMessage(content, false, type)
      }, minBubbleInterval - timeSinceLastBubble)
    } else {
      addMessage(content, false, type)
    }

    lastBubbleTime = now
    messageBuffer = []
  }

  const flushRemaining = () => {
    if (messageBuffer.length > 0) {
      createBubble(messageBuffer.join(''), 'ai-final')
    }
  }

  sseConnection = chatWithManus(message, chatId.value, {
    onMessage: (data) => {
      const frame = parseManusSseFrame(data)

      switch (frame.type) {
        case ManusFrameType.SESSION_ID:
          currentSessionId.value = frame.payload
          return
        case ManusFrameType.THOUGHT:
          addMessage(frame.payload, false, 'ai-thought')
          return
        case ManusFrameType.WAITING_FOR_USER:
          waitingForUser.value = true
          addMessage(frame.payload, false, 'ai-question')
          connectionStatus.value = 'waiting'
          return
        case ManusFrameType.USER_ANSWER_RECEIVED:
          waitingForUser.value = false
          connectionStatus.value = 'connecting'
          return
        case ManusFrameType.USER_ANSWER_TIMEOUT:
          waitingForUser.value = false
          addMessage('用户超时未回答，继续执行...', false, 'ai-system')
          connectionStatus.value = 'connecting'
          return
        case ManusFrameType.STOPPED:
          addMessage(frame.payload, false, 'ai-system')
          markIdle()
          closeSse()
          return
        default:
          break
      }

      messageBuffer.push(frame.payload)
      const combinedText = messageBuffer.join('')
      const lastChar = frame.payload.charAt(frame.payload.length - 1)
      const hasCompleteSentence = chineseEndPunctuation.includes(lastChar) || frame.payload.includes('\n\n')
      const isLongEnough = combinedText.length > 40

      if (hasCompleteSentence || isLongEnough) {
        createBubble(combinedText)
      }
    },
    onDone: () => {
      flushRemaining()
      markIdle()
      sseConnection = null
    },
    onError: (err) => {
      markIdle()
      connectionStatus.value = 'error'
      addMessage(`❌ ${err?.message || '与AI连接失败，请稍后重试'}`, false, 'ai-error')
      sseConnection = null
    }
  })
}

const stopChat = async () => {
  if (!currentSessionId.value) {
    console.error('没有活动的会话ID')
    return
  }

  try {
    await apiStopChat(currentSessionId.value)
    markIdle()
    closeSse()
    addMessage('已停止AI回复', false, 'ai-system')
  } catch (error) {
    console.error('停止失败:', error)
    addMessage('停止失败，请重试', false, 'ai-error')
  }
}

const submitAnswer = async (answer) => {
  if (!currentSessionId.value) {
    console.error('没有活动的会话ID')
    return
  }

  try {
    await submitUserAnswer(currentSessionId.value, answer)
    addMessage(answer, true, 'user-answer')
    waitingForUser.value = false
    connectionStatus.value = 'connecting'
  } catch (error) {
    console.error('提交回答失败:', error)
    addMessage('提交回答失败，请重试', false, 'ai-error')
  }
}

const goBack = () => {
  router.push('/')
}

onMounted(() => {
  chatId.value = generateChatId('manus')
  addMessage('你好，我是AI超级智能体。我可以解答各类问题，提供专业建议，请问有什么可以帮助你的吗？', false)
})

onBeforeUnmount(() => {
  closeSse()
})
</script>

<style scoped>
.super-agent-container {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  background-color: #f9fbff;
}

.header {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  padding: 16px 24px;
  background-color: #3f51b5;
  color: white;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  position: sticky;
  top: 0;
  z-index: 10;
}

.back-button {
  font-size: 16px;
  cursor: pointer;
  display: flex;
  align-items: center;
  transition: opacity 0.2s;
  justify-self: start;
}

.back-button:hover {
  opacity: 0.8;
}

.back-button:before {
  content: '←';
  margin-right: 8px;
}

.title {
  font-size: 20px;
  font-weight: bold;
  margin: 0;
  text-align: center;
  justify-self: center;
}

.chat-id {
  font-size: 14px;
  opacity: 0.8;
  justify-self: end;
}

.placeholder {
  width: 1px;
  justify-self: end;
}

.content-wrapper {
  display: flex;
  flex-direction: column;
  flex: 1;
  height: calc(100vh - 56px);
}

.chat-area {
  flex: 1;
  padding: 16px;
  overflow: hidden;
  position: relative;
  min-height: calc(100vh - 56px);
  height: calc(100vh - 56px);
}

@media (max-width: 768px) {
  .header {
    padding: 12px 16px;
  }

  .title {
    font-size: 18px;
  }

  .chat-id {
    font-size: 12px;
  }

  .content-wrapper {
    height: calc(100vh - 48px);
  }

  .chat-area {
    padding: 12px;
    min-height: calc(100vh - 48px);
    height: calc(100vh - 48px);
  }
}

@media (max-width: 480px) {
  .header {
    padding: 10px 12px;
  }

  .back-button {
    font-size: 14px;
  }

  .title {
    font-size: 16px;
  }

  .chat-id {
    display: none;
  }

  .content-wrapper {
    height: calc(100vh - 42px);
  }

  .chat-area {
    padding: 8px;
    min-height: calc(100vh - 42px);
    height: calc(100vh - 42px);
  }
}
</style>

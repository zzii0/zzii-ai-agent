<template>
  <div class="love-master-container">
    <div class="header">
      <div class="back-button" @click="goBack">返回</div>
      <h1 class="title">AI恋爱大师</h1>
      <div class="chat-id">会话ID: {{ chatId }}</div>
    </div>

    <div class="content-wrapper">
      <div class="chat-area">
        <ChatRoom
            :messages="messages"
            :connection-status="connectionStatus"
            ai-type="love"
            @send-message="sendMessage"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { useHead } from '@vueuse/head'
import ChatRoom from '../components/ChatRoom.vue'
import { chatWithLoveApp } from '../api'

// 设置页面标题和元数据
useHead({
  title: 'AI恋爱大师 - zziiAI超级智能体应用平台',
  meta: [
    {
      name: 'description',
      content: 'AI恋爱大师是zziiAI超级智能体应用平台的专业情感顾问，帮你解答各种恋爱问题，提供情感建议'
    },
    {
      name: 'keywords',
      content: 'AI恋爱大师,情感顾问,恋爱咨询,AI聊天,情感问题,zzii,AI智能体'
    }
  ]
})

const router = useRouter()
const messages = ref([])
const chatId = ref('')
const connectionStatus = ref('disconnected')
let eventSource = null

// 生成随机会话ID
const generateChatId = () => {
  return 'love_' + Math.random().toString(36).substring(2, 10)
}

// 添加消息到列表
const addMessage = (content, isUser) => {
  messages.value.push({
    content,
    isUser,
    time: new Date().getTime()
  })
}

// 发送消息
const sendMessage = (message) => {
  addMessage(message, true)

  // 连接SSE
  if (eventSource) {
    eventSource.close()
  }

  // 创建一个空的AI回复消息
  const aiMessageIndex = messages.value.length
  addMessage('', false)

  connectionStatus.value = 'connecting'
  eventSource = chatWithLoveApp(message, chatId.value)

  // 监听SSE消息
  eventSource.onmessage = (event) => {
    const data = event.data

    // 检查是否是错误响应
    try {
      const parsedData = JSON.parse(data)
      if (parsedData.code && parsedData.code !== 0) {
        // 显示错误信息
        if (aiMessageIndex < messages.value.length) {
          messages.value[aiMessageIndex].content = `❌ ${parsedData.message || '发生错误'}`
        }
        connectionStatus.value = 'error'
        eventSource.close()
        return
      }
    } catch (e) {
      // 不是JSON格式，继续处理正常消息
    }

    if (data && data !== '[DONE]') {
      // 更新最新的AI消息内容，而不是创建新消息
      if (aiMessageIndex < messages.value.length) {
        messages.value[aiMessageIndex].content += data
      }
    }

    if (data === '[DONE]') {
      connectionStatus.value = 'disconnected'
      eventSource.close()
      return
    }
  }

  // 监听SSE错误
  eventSource.onerror = (error) => {
    console.error('SSE Error:', error)

    // EventSource.readyState: 0=CONNECTING, 1=OPEN, 2=CLOSED
    // 如果连接已经关闭（readyState === 2），说明是正常结束，不显示错误
    if (eventSource.readyState === EventSource.CLOSED) {
      console.log('SSE connection closed normally')
      if (connectionStatus.value !== 'disconnected') {
        connectionStatus.value = 'disconnected'
      }
      return
    }

    // readyState === 0 (CONNECTING) 说明服务端已关闭连接，浏览器尝试自动重连
    // 这是 SSE 正常结束的行为，应视为连接完成而非错误
    if (eventSource.readyState === EventSource.CONNECTING) {
      console.log('SSE connection closed by server, auto-reconnecting detected')
      if (connectionStatus.value !== 'disconnected') {
        connectionStatus.value = 'disconnected'
      }
      eventSource.close()
      return
    }

    // 只有在连接打开状态下出错才显示错误
    if (eventSource.readyState === EventSource.OPEN) {
      connectionStatus.value = 'error'

      if (aiMessageIndex < messages.value.length) {
        messages.value[aiMessageIndex].content = '❌ 与AI连接失败，请稍后重试'
      }
    }

    eventSource.close()
  }
}

// 返回主页
const goBack = () => {
  router.push('/')
}

// 页面加载时添加欢迎消息
onMounted(() => {
  // 生成聊天ID
  chatId.value = generateChatId()

  // 添加欢迎消息
  addMessage('欢迎来到AI恋爱大师，请告诉我你的恋爱问题，我会尽力给予帮助和建议。', false)
})

// 组件销毁前关闭SSE连接
onBeforeUnmount(() => {
  if (eventSource) {
    eventSource.close()
  }
})
</script>

<style scoped>
.love-master-container {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  background-color: #fff9f9;
}

.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 24px;
  background-color: #ff6b8b;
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
}

.chat-id {
  font-size: 14px;
  opacity: 0.8;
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
  /* 设置最小高度确保内容显示正常 */
  min-height: calc(100vh - 56px);
  height: calc(100vh - 56px);
}

/* 响应式样式 */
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

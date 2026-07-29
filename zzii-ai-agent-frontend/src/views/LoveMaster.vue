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
import { generateChatId } from '../utils/chat'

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
let sseConnection = null

const addMessage = (content, isUser) => {
  messages.value.push({
    content,
    isUser,
    time: new Date().getTime()
  })
}

const closeSse = () => {
  if (sseConnection) {
    sseConnection.close()
    sseConnection = null
  }
}

const sendMessage = (message) => {
  addMessage(message, true)
  closeSse()

  const aiMessageIndex = messages.value.length
  addMessage('', false)
  connectionStatus.value = 'connecting'

  sseConnection = chatWithLoveApp(message, chatId.value, {
    onMessage: (data) => {
      if (aiMessageIndex < messages.value.length) {
        messages.value[aiMessageIndex].content += data
      }
    },
    onDone: () => {
      connectionStatus.value = 'disconnected'
      sseConnection = null
    },
    onError: (err) => {
      connectionStatus.value = 'error'
      if (aiMessageIndex < messages.value.length) {
        messages.value[aiMessageIndex].content =
            `❌ ${err?.message || '与AI连接失败，请稍后重试'}`
      }
      sseConnection = null
    }
  })
}

const goBack = () => {
  router.push('/')
}

onMounted(() => {
  chatId.value = generateChatId('love')
  addMessage('欢迎来到AI恋爱大师，请告诉我你的恋爱问题，我会尽力给予帮助和建议。', false)
})

onBeforeUnmount(() => {
  closeSse()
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

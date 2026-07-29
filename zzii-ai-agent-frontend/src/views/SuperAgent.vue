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
let eventSource = null

const API_BASE_URL = process.env.NODE_ENV === 'production' ? '/api' : 'http://localhost:8123/api'

// 生成随机会话ID
const generateChatId = () => {
  return 'manus_' + Math.random().toString(36).substring(2, 10)
}

const addMessage = (content, isUser, type = '') => {
  const processedContent = processFileLinks(content);
  messages.value.push({
    content: processedContent,
    isUser,
    type,
    time: new Date().getTime()
  })
}

const processFileLinks = (content) => {
  if (!content) return content;

  // 获取当前用户的 token
  const token = localStorage.getItem('token') || '';

  const filePattern = /(文件路径[：:]?\s*)(.*?[\\/](?:tmp|download)[\\/][^\s]+\.(?:pdf|jpg|jpeg|png|gif))/gi;

  let result = content.replace(filePattern, (match, prefix, fullPath) => {
    // 提取相对路径（逻辑不变）
    let relativePath = '';
    const tmpIndex = fullPath.lastIndexOf('/tmp/');
    const tmpBackslashIndex = fullPath.lastIndexOf('\\tmp\\');
    const downloadIndex = fullPath.lastIndexOf('/download/');
    const downloadBackslashIndex = fullPath.lastIndexOf('\\download\\');

    if (tmpIndex !== -1) {
      relativePath = fullPath.substring(tmpIndex + 5);
    } else if (tmpBackslashIndex !== -1) {
      relativePath = fullPath.substring(tmpBackslashIndex + 6).replace(/\\/g, '/');
    } else if (downloadIndex !== -1) {
      relativePath = fullPath.substring(downloadIndex + 10);
    } else if (downloadBackslashIndex !== -1) {
      relativePath = fullPath.substring(downloadBackslashIndex + 11).replace(/\\/g, '/');
    }

    const fileName = fullPath.split(/[\\/]/).pop();
    const isPDF = fileName.toLowerCase().endsWith('.pdf');
    const icon = isPDF ? '📄' : '📥';

    // 构建下载 URL，并加上 token 参数
    let downloadUrl = `${API_BASE_URL}/ai/download?filePath=${encodeURIComponent(relativePath)}`;
    if (token) {
      downloadUrl += `&token=${encodeURIComponent(token)}`;
    }

    return `<a href="${downloadUrl}" target="_blank" class="file-download-link ${isPDF ? 'pdf-file' : ''}">${icon} ${fileName}</a>`;
  });

  return result;
};

const sendMessage = (message) => {
  addMessage(message, true, 'user-question')

  if (eventSource) {
    eventSource.close()
  }

  connectionStatus.value = 'connecting'
  waitingForUser.value = false
  isGenerating.value = true

  let messageBuffer = [];
  let lastBubbleTime = Date.now();
  let isFirstResponse = true;

  const chineseEndPunctuation = ['。', '！', '？', '…'];
  const minBubbleInterval = 800;

  const createBubble = (content, type = 'ai-answer') => {
    if (!content.trim()) return;

    const now = Date.now();
    const timeSinceLastBubble = now - lastBubbleTime;

    if (isFirstResponse) {
      addMessage(content, false, type);
      isFirstResponse = false;
    } else if (timeSinceLastBubble < minBubbleInterval) {
      setTimeout(() => {
        addMessage(content, false, type);
      }, minBubbleInterval - timeSinceLastBubble);
    } else {
      addMessage(content, false, type);
    }

    lastBubbleTime = now;
    messageBuffer = [];
  };

  eventSource = chatWithManus(message, chatId.value)

  eventSource.onmessage = (event) => {
    const data = event.data

    // 检查是否是错误响应
    try {
      const parsedData = JSON.parse(data)
      if (parsedData.code && parsedData.code !== 0) {
        // 显示错误信息
        addMessage(`❌ ${parsedData.message || '发生错误'}`, false, 'ai-error');
        isGenerating.value = false;
        connectionStatus.value = 'disconnected';
        eventSource.close();
        return;
      }
    } catch (e) {
      // 不是JSON格式，继续处理正常消息
    }

    if (data.startsWith('[SESSION_ID]')) {
      currentSessionId.value = data.substring('[SESSION_ID]'.length);
      console.log('会话ID:', currentSessionId.value);
      return;
    }

    if (data.startsWith('[THOUGHT]')) {
      const thought = data.substring('[THOUGHT]'.length);
      addMessage(thought, false, 'ai-thought');
      return;
    }

    if (data.startsWith('[AI_RESPONSE]')) {
      const response = data.substring('[AI_RESPONSE]'.length);
      addMessage(response, false, 'ai-answer');
      return;
    }

    if (data.startsWith('[WAITING_FOR_USER]')) {
      const question = data.substring('[WAITING_FOR_USER]'.length);
      waitingForUser.value = true;

      addMessage(question, false, 'ai-question');

      connectionStatus.value = 'waiting'
      return;
    }

    if (data.startsWith('[USER_ANSWER_RECEIVED]')) {
      waitingForUser.value = false;
      connectionStatus.value = 'connecting';
      return;
    }

    if (data === '[USER_ANSWER_TIMEOUT]') {
      waitingForUser.value = false;
      addMessage('用户超时未回答，继续执行...', false, 'ai-system');
      connectionStatus.value = 'connecting';
      return;
    }

    if (data.startsWith('[STOPPED]')) {
      const message = data.substring('[STOPPED]'.length);
      addMessage(message, false, 'ai-system');
      isGenerating.value = false;
      connectionStatus.value = 'disconnected';
      eventSource.close();
      return;
    }

    if (data && data !== '[DONE]') {
      messageBuffer.push(data);

      const combinedText = messageBuffer.join('');

      const lastChar = data.charAt(data.length - 1);
      const hasCompleteSentence = chineseEndPunctuation.includes(lastChar) || data.includes('\n\n');
      const isLongEnough = combinedText.length > 40;

      if (hasCompleteSentence || isLongEnough) {
        createBubble(combinedText);
      }
    }

    if (data === '[DONE]') {
      if (messageBuffer.length > 0) {
        const remainingContent = messageBuffer.join('');
        createBubble(remainingContent, 'ai-final');
      }

      waitingForUser.value = false;
      isGenerating.value = false;
      connectionStatus.value = 'disconnected'
      eventSource.close()
    }
  }

  eventSource.onerror = (error) => {
    console.error('SSE Error:', error)

    // EventSource.readyState: 0=CONNECTING, 1=OPEN, 2=CLOSED
    // 如果连接已经关闭（readyState === 2），说明是正常结束，不显示错误
    if (eventSource.readyState === EventSource.CLOSED) {
      console.log('SSE connection closed normally')
      return
    }

    // readyState === 0 (CONNECTING) 说明服务端已关闭连接，浏览器尝试自动重连
    // 这是 SSE 正常结束的行为，应视为连接完成而非错误
    if (eventSource.readyState === EventSource.CONNECTING) {
      console.log('SSE connection closed by server, auto-reconnecting detected')
      connectionStatus.value = 'disconnected'
      waitingForUser.value = false
      isGenerating.value = false
      eventSource.close()
      return
    }

    // 只有在连接打开状态下出错才显示错误
    if (eventSource.readyState === EventSource.OPEN) {
      connectionStatus.value = 'error'
      waitingForUser.value = false
      isGenerating.value = false

      // 显示错误信息
      addMessage('❌ 与AI连接失败，请稍后重试', false, 'ai-error')
    }

    eventSource.close()
  }
}

const stopChat = async () => {
  if (!currentSessionId.value) {
    console.error('没有活动的会话ID')
    return
  }

  try {
    await apiStopChat(currentSessionId.value)
    isGenerating.value = false
    connectionStatus.value = 'disconnected'
    if (eventSource) {
      eventSource.close()
    }
    addMessage('已停止AI回复', false, 'ai-system')
  } catch (error) {
    console.error('停止失败:', error)
    addMessage('停止失败，请重试', false, 'system-error')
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
    addMessage('提交回答失败，请重试', false, 'system-error')
  }
}

const goBack = () => {
  router.push('/')
}

onMounted(() => {
  chatId.value = generateChatId()
  addMessage('你好，我是AI超级智能体。我可以解答各类问题，提供专业建议，请问有什么可以帮助你的吗？', false)
})

onBeforeUnmount(() => {
  if (eventSource) {
    eventSource.close()
  }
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
</style>

import axios from 'axios'
import { API_BASE_URL } from '../config'

const request = axios.create({
  baseURL: API_BASE_URL,
  timeout: 60000
})

// 请求拦截器 - 自动添加 Token
request.interceptors.request.use(
    config => {
      const token = localStorage.getItem('token')
      if (token) {
        config.headers.Authorization = `Bearer ${token}`
      }
      return config
    },
    error => {
      return Promise.reject(error)
    }
)

// 响应拦截器 - 处理 401 错误
request.interceptors.response.use(
    response => response,
    error => {
      if (error.response && error.response.status === 401) {
        localStorage.removeItem('token')
        localStorage.removeItem('username')
        window.location.href = '/login'
      }
      return Promise.reject(error)
    }
)

/**
 * 建立 SSE 连接。
 * EventSource 无法自定义 Authorization，仅此处通过 ?token= 传鉴权（与后端约定一致）。
 *
 * @returns {{ close: () => void, eventSource: EventSource }}
 */
export const connectSSE = (url, params = {}, handlers = {}) => {
  const { onMessage, onError, onDone } = handlers
  const token = localStorage.getItem('token')
  const paramsWithToken = { ...params }
  if (token) {
    paramsWithToken.token = token
  }

  const queryString = Object.keys(paramsWithToken)
      .map(key => `${encodeURIComponent(key)}=${encodeURIComponent(paramsWithToken[key] ?? '')}`)
      .join('&')

  const fullUrl = `${API_BASE_URL}${url}?${queryString}`
  const eventSource = new EventSource(fullUrl)

  let closedByClient = false
  let finished = false
  let opened = false

  const finish = (fn) => {
    if (finished) return
    finished = true
    fn?.()
  }

  const close = () => {
    closedByClient = true
    finished = true
    eventSource.close()
  }

  eventSource.onopen = () => {
    opened = true
  }

  eventSource.onmessage = event => {
    const data = event.data

    // 业务错误（服务端以 JSON 文本帧下发）
    try {
      const parsedData = JSON.parse(data)
      if (parsedData && typeof parsedData.code === 'number' && parsedData.code !== 0) {
        eventSource.close()
        finish(() => onError?.(parsedData))
        return
      }
    } catch {
      // 普通文本帧
    }

    if (data === '[DONE]') {
      eventSource.close()
      finish(() => onDone?.())
      return
    }

    onMessage?.(data)
  }

  eventSource.onerror = () => {
    // 主动关闭或已正常结束：忽略后续 error / 自动重连
    if (closedByClient || finished) {
      eventSource.close()
      return
    }

    // 从未成功打开就失败（常见于 401/网络错误），不要当成正常结束
    if (!opened) {
      eventSource.close()
      finish(() => onError?.({ code: 500, message: '连接失败，请检查登录状态或稍后重试' }))
      return
    }

    // readyState CLOSED：通常是正常收尾
    if (eventSource.readyState === EventSource.CLOSED) {
      finish(() => onDone?.())
      return
    }

    // 服务端关闭流后浏览器会进入 CONNECTING 并尝试重连 —— 视为正常结束，禁止重连
    if (eventSource.readyState === EventSource.CONNECTING) {
      eventSource.close()
      finish(() => onDone?.())
      return
    }

    // OPEN 状态下出错才当作失败
    if (eventSource.readyState === EventSource.OPEN) {
      eventSource.close()
      finish(() => onError?.({ code: 500, message: '与AI连接失败，请稍后重试' }))
    }
  }

  return { close, eventSource }
}

export const chatWithLoveApp = (message, chatId, handlers) => {
  return connectSSE('/ai/love_app/chat/sse', { message, chatId }, handlers)
}

export const chatWithManus = (message, chatId, handlers) => {
  return connectSSE('/ai/manus/chat', { message, chatId }, handlers)
}

export const submitUserAnswer = (sessionId, answer) => {
  // 使用 POST，避免回答出现在查询字符串 / 访问日志中
  return request.post('/ai/manus/answer', null, {
    params: { sessionId, answer }
  })
}

export const stopChat = (sessionId) => {
  return request.post('/ai/manus/stop', null, {
    params: { sessionId }
  })
}

/**
 * 通过 Authorization 头下载文件，避免把 JWT 写进页面链接 / 浏览器历史。
 */
export const downloadProtectedFile = async (filePath) => {
  const response = await request.get('/ai/download', {
    params: { filePath },
    responseType: 'blob'
  })

  const contentType = response.headers['content-type'] || ''
  if (contentType.includes('application/json')) {
    const text = await response.data.text()
    let message = '文件下载失败'
    try {
      const body = JSON.parse(text)
      message = body.message || message
    } catch {
      // ignore
    }
    throw new Error(message)
  }

  let fileName = String(filePath).split(/[\\/]/).pop() || 'download'
  const disposition = response.headers['content-disposition']
  if (disposition) {
    const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
    const plainMatch = disposition.match(/filename="?([^";]+)"?/i)
    if (utf8Match?.[1]) {
      fileName = decodeURIComponent(utf8Match[1])
    } else if (plainMatch?.[1]) {
      fileName = plainMatch[1]
    }
  }

  const blobUrl = URL.createObjectURL(response.data)
  const anchor = document.createElement('a')
  anchor.href = blobUrl
  anchor.download = fileName
  document.body.appendChild(anchor)
  anchor.click()
  document.body.removeChild(anchor)
  URL.revokeObjectURL(blobUrl)
}

// 认证相关 API
export const login = (username, password) => {
  return request.post('/user/login', { username, password })
}

export const register = (username, password, email) => {
  return request.post('/user/register', { username, password, email })
}

export default {
  chatWithLoveApp,
  chatWithManus,
  submitUserAnswer,
  stopChat,
  downloadProtectedFile,
  login,
  register
}

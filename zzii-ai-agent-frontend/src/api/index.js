import axios from 'axios'

const API_BASE_URL = process.env.NODE_ENV === 'production'
    ? '/api'
    : 'http://localhost:8123/api'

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

export const connectSSE = (url, params, onMessage, onError) => {
    const token = localStorage.getItem('token')
    const paramsWithToken = { ...params }
    if (token) {
        paramsWithToken.token = token
    }

    const queryString = Object.keys(paramsWithToken)
        .map(key => `${encodeURIComponent(key)}=${encodeURIComponent(paramsWithToken[key])}`)
        .join('&')

    const fullUrl = `${API_BASE_URL}${url}?${queryString}`

    // 使用 fetch 而不是 EventSource，以便处理错误响应
    const eventSource = new EventSource(fullUrl)

    eventSource.onmessage = event => {
        let data = event.data

        // 检查是否是错误响应（JSON格式）
        try {
            const parsedData = JSON.parse(data)
            if (parsedData.code && parsedData.code !== 0) {
                // 这是错误响应，调用错误处理函数
                if (onError) onError(parsedData)
                eventSource.close()
                return
            }
        } catch (e) {
            // 不是JSON，继续处理
        }

        if (data === '[DONE]') {
            if (onMessage) onMessage('[DONE]')
        } else {
            if (onMessage) onMessage(data)
        }
    }

    eventSource.onerror = error => {
        // 尝试获取错误详情
        fetch(fullUrl).then(response => {
            if (!response.ok) {
                response.json().then(errorData => {
                    if (onError) onError(errorData)
                }).catch(() => {
                    if (onError) onError({ code: response.status, message: '连接错误' })
                })
            } else {
                if (onError) onError(error)
            }
        }).catch(() => {
            if (onError) onError({ code: 500, message: '网络连接失败' })
        })

        eventSource.close()
    }

    return eventSource
}


export const chatWithLoveApp = (message, chatId) => {
  return connectSSE('/ai/love_app/chat/sse', { message, chatId })
}

export const chatWithManus = (message, chatId) => {
  return connectSSE('/ai/manus/chat', { message, chatId })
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
    login,
    register
}

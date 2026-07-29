/** 前端运行时配置 */
export const API_BASE_URL = process.env.NODE_ENV === 'production'
  ? '/api'
  : 'http://localhost:8123/api'

export const APP_NAME = 'zziiAI超级智能体应用平台'

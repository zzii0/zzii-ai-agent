/**
 * 生成前端会话 ID（仅用于 UI 展示与请求参数，非后端 Agent sessionId）。
 */
export function generateChatId(prefix) {
  const safePrefix = prefix || 'chat'
  return `${safePrefix}_${Math.random().toString(36).substring(2, 10)}`
}

/**
 * Manus SSE 协议帧解析（与后端约定保持一致）。
 */
export const ManusFrameType = Object.freeze({
  SESSION_ID: 'SESSION_ID',
  THOUGHT: 'THOUGHT',
  WAITING_FOR_USER: 'WAITING_FOR_USER',
  USER_ANSWER_RECEIVED: 'USER_ANSWER_RECEIVED',
  USER_ANSWER_TIMEOUT: 'USER_ANSWER_TIMEOUT',
  STOPPED: 'STOPPED',
  CONTENT: 'CONTENT'
})

const PREFIXES = [
  ['[SESSION_ID]', ManusFrameType.SESSION_ID],
  ['[THOUGHT]', ManusFrameType.THOUGHT],
  ['[WAITING_FOR_USER]', ManusFrameType.WAITING_FOR_USER],
  ['[USER_ANSWER_RECEIVED]', ManusFrameType.USER_ANSWER_RECEIVED],
  ['[STOPPED]', ManusFrameType.STOPPED]
]

/**
 * @returns {{ type: string, payload: string }}
 */
export function parseManusSseFrame(data) {
  if (data == null) {
    return { type: ManusFrameType.CONTENT, payload: '' }
  }

  const text = String(data)

  if (text === '[USER_ANSWER_TIMEOUT]') {
    return { type: ManusFrameType.USER_ANSWER_TIMEOUT, payload: '' }
  }

  for (const [prefix, type] of PREFIXES) {
    if (text.startsWith(prefix)) {
      return { type, payload: text.substring(prefix.length) }
    }
  }

  return { type: ManusFrameType.CONTENT, payload: text }
}

/**
 * Escape text for safe HTML insertion (XSS defense).
 */
export function escapeHtml(text) {
  if (text == null) return ''
  return String(text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

const FILE_PATH_PATTERN =
  /(文件路径[：:]?\s*)((?:(?![<>"'`]).)*?[\\/](?:tmp|download)[\\/][^\s<>"'`]+\.(?:pdf|jpg|jpeg|png|gif))/gi

function extractRelativePath(fullPath) {
  const normalized = String(fullPath)
  const tmpIndex = normalized.lastIndexOf('/tmp/')
  const tmpBackslashIndex = normalized.lastIndexOf('\\tmp\\')
  const downloadIndex = normalized.lastIndexOf('/download/')
  const downloadBackslashIndex = normalized.lastIndexOf('\\download\\')

  if (tmpIndex !== -1) {
    return normalized.substring(tmpIndex + 5)
  }
  if (tmpBackslashIndex !== -1) {
    return normalized.substring(tmpBackslashIndex + 6).replace(/\\/g, '/')
  }
  if (downloadIndex !== -1) {
    return normalized.substring(downloadIndex + 10)
  }
  if (downloadBackslashIndex !== -1) {
    return normalized.substring(downloadBackslashIndex + 11).replace(/\\/g, '/')
  }
  return ''
}

function isSafeRelativePath(relativePath) {
  if (!relativePath) return false
  // Block path traversal and absolute / protocol-like values
  if (relativePath.includes('..')) return false
  if (/^[a-zA-Z]:/.test(relativePath)) return false
  if (relativePath.startsWith('/') || relativePath.startsWith('\\')) return false
  if (/^[a-z][a-z0-9+.-]*:/i.test(relativePath)) return false
  return true
}

/**
 * Convert raw AI/user-facing text into safe HTML.
 * Escapes all markup; only injects download anchors we construct ourselves.
 */
export function toSafeAiHtml(rawContent, options = {}) {
  const { apiBaseUrl = '', token = '' } = options
  if (rawContent == null || rawContent === '') return ''

  const text = String(rawContent)
  const chunks = []
  let lastIndex = 0
  const re = new RegExp(FILE_PATH_PATTERN.source, 'gi')
  let match

  while ((match = re.exec(text)) !== null) {
    if (match.index > lastIndex) {
      chunks.push({ type: 'text', value: text.slice(lastIndex, match.index) })
    }
    chunks.push({ type: 'file', prefix: match[1], fullPath: match[2] })
    lastIndex = match.index + match[0].length
  }
  if (lastIndex < text.length) {
    chunks.push({ type: 'text', value: text.slice(lastIndex) })
  }
  if (chunks.length === 0) {
    return escapeHtml(text)
  }

  return chunks
    .map((chunk) => {
      if (chunk.type === 'text') {
        return escapeHtml(chunk.value)
      }

      const relativePath = extractRelativePath(chunk.fullPath)
      if (!isSafeRelativePath(relativePath)) {
        return escapeHtml(chunk.prefix + chunk.fullPath)
      }

      const fileName = chunk.fullPath.split(/[\\/]/).pop() || 'file'
      const isPdf = fileName.toLowerCase().endsWith('.pdf')
      const icon = isPdf ? '📄' : '📥'
      let downloadUrl = `${apiBaseUrl}/ai/download?filePath=${encodeURIComponent(relativePath)}`
      if (token) {
        downloadUrl += `&token=${encodeURIComponent(token)}`
      }

      const className = isPdf ? 'file-download-link pdf-file' : 'file-download-link'
      return (
        `${escapeHtml(chunk.prefix)}` +
        `<a href="${escapeHtml(downloadUrl)}" target="_blank" rel="noopener noreferrer" class="${className}">` +
        `${icon} ${escapeHtml(fileName)}` +
        `</a>`
      )
    })
    .join('')
}

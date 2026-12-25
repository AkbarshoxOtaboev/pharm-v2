const DEVICE_KEY = 'pharm-device-id'
const SESSION_KEY = 'pharm-session-id'

function newId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

export function getDeviceId() {
  let id = localStorage.getItem(DEVICE_KEY)
  if (!id) {
    id = newId()
    localStorage.setItem(DEVICE_KEY, id)
  }
  return id
}

export function getSessionId() {
  let id = sessionStorage.getItem(SESSION_KEY)
  if (!id && localStorage.getItem('accessToken')) {
    id = newId()
    sessionStorage.setItem(SESSION_KEY, id)
  }
  return id
}

export function startAuditSession() {
  sessionStorage.setItem(SESSION_KEY, newId())
}

export function clearAuditSession() {
  sessionStorage.removeItem(SESSION_KEY)
}

export function auditHeaders() {
  const headers: Record<string, string> = {
    'X-Device-Id': getDeviceId(),
  }
  const sessionId = getSessionId()
  if (sessionId) headers['X-Session-Id'] = sessionId
  return headers
}

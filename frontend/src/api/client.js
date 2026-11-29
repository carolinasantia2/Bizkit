/*
  Shared fetch wrapper. Every feature's API file calls these helpers, so the
  base URL, JSON handling and error format live in one place.

  Errors are thrown as ApiError, carrying the shared error format from
  docs/api.md: { code, message }, plus the HTTP status.
*/

const BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api').replace(/\/+$/, '')

export class ApiError extends Error {
  constructor(status, code, message) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }

  /** The error in the shared format: { code, message }. */
  get error() {
    return { code: this.code, message: this.message }
  }
}

async function request(method, path, body) {
  const headers = { Accept: 'application/json' }
  const options = { method, headers }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    options.body = JSON.stringify(body)
  }

  let response
  try {
    response = await fetch(BASE_URL + path, options)
  } catch {
    // Network failures and CORS refusals both land here; the browser hides which.
    throw new ApiError(0, 'NETWORK_ERROR', "Can't reach the server. Check that the backend is running.")
  }

  const text = await response.text()
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = null
    }
  }

  if (!response.ok) {
    const code = data?.error?.code ?? `HTTP_${response.status}`
    const message = data?.error?.message ?? `The server answered with status ${response.status}.`
    throw new ApiError(response.status, code, message)
  }

  return data
}

export const api = {
  get: (path) => request('GET', path),
  post: (path, body) => request('POST', path, body),
  put: (path, body) => request('PUT', path, body),
  patch: (path, body) => request('PATCH', path, body),
  delete: (path) => request('DELETE', path),
}

export { BASE_URL }

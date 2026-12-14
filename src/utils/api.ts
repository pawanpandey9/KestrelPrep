/**
 * Centralized API utility for KestrelPrep.
 *
 * - Automatically attaches the Bearer token from localStorage.
 * - Detects 401 responses (token expired/invalid) and clears local
 *   auth state, then redirects to /login — preventing silent 403 loops.
 * - Does NOT handle 403 from authorization failures (wrong role, etc.)
 *   as those are legitimate security denials.
 */

export const API_BASE = (import.meta.env.VITE_API_URL || (import.meta.env.DEV ? 'http://localhost:8080' : '')).replace(/\/+$/, '')

/** Returns true when the stored JWT has expired (client-side check). */
export function isTokenExpired(token: string): boolean {
  try {
    const [, payloadB64] = token.split('.')
    if (!payloadB64) return true
    const payload = JSON.parse(atob(payloadB64.replace(/-/g, '+').replace(/_/g, '/')))
    if (!payload.exp) return false
    // exp is in seconds; Date.now() is in ms
    return Date.now() >= payload.exp * 1000
  } catch {
    return true
  }
}

/** Clears auth state and redirects to /login. */
export function clearAuthAndRedirect(): void {
  localStorage.removeItem('token')
  localStorage.removeItem('refreshToken')
  localStorage.removeItem('user')
  // Hard redirect so all component state is wiped
  window.location.href = '/login'
}

/**
 * Wraps `fetch` with automatic Authorization header injection
 * and 401 detection / redirect.
 *
 * Usage:
 *   const res = await apiFetch('/api/profile/me')
 *   if (!res.ok) throw new Error('...')
 */
export async function apiFetch(
  path: string,
  options: RequestInit = {}
): Promise<Response> {
  const token = localStorage.getItem('token') ?? ''

  // Client-side expiry check — saves a round-trip and shows a clear message
  if (token && isTokenExpired(token)) {
    clearAuthAndRedirect()
    // Return a synthetic 401 response so callers that await this get a Response
    return new Response(JSON.stringify({ error: 'Session expired. Please log in again.' }), {
      status: 401,
      headers: { 'Content-Type': 'application/json' },
    })
  }

  const headers: Record<string, string> = {
    ...(options.headers as Record<string, string>),
  }

  if (token) {
    headers['Authorization'] = `Bearer ${token}`
  }

  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
  })

  // 401 → token is expired/invalid on the server side → force re-login
  if (response.status === 401) {
    clearAuthAndRedirect()
  }

  return response
}

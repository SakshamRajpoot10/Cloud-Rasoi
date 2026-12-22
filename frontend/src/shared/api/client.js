/**
 * Cloud Rasoi 2.0 — Same-Origin API Client
 * Keeps JWT access token in memory ONLY (never localStorage).
 * Purges legacy insecure `localStorage.user` on startup.
 */

let accessToken = null;
let csrfToken = null;

// Purge legacy browser identity storage immediately
try {
  if (typeof window !== 'undefined' && window.localStorage.getItem('user')) {
    window.localStorage.removeItem('user');
  }
} catch {
  // Ignore storage restrictions
}

export function setAccessToken(token) {
  accessToken = token || null;
}

export function getAccessToken() {
  return accessToken;
}

export function formatINR(paiseOrRupees, isPaise = true) {
  const rupees = isPaise ? (Number(paiseOrRupees || 0) / 100) : Number(paiseOrRupees || 0);
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: rupees % 1 === 0 ? 0 : 2,
  }).format(rupees);
}

export function createIdempotencyKey() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return 'idem-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

export async function apiRequest(path, options = {}) {
  const headers = new Headers(options.headers || {});
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (accessToken && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${accessToken}`);
  }
  if (csrfToken && !headers.has('X-XSRF-TOKEN')) {
    headers.set('X-XSRF-TOKEN', csrfToken);
  }

  const res = await fetch(path, {
    ...options,
    headers,
    credentials: 'include',
    body: options.body && !(options.body instanceof FormData) && typeof options.body !== 'string'
      ? JSON.stringify(options.body)
      : options.body,
  });

  if (res.status === 204) return null;

  const contentType = res.headers.get('content-type') || '';
  const isJson = contentType.includes('json');
  const data = isJson ? await res.json().catch(() => null) : null;

  if (!res.ok) {
    const err = new Error(
      (data && (data.detail || data.message || data.title)) ||
      (res.status === 503 ? 'Service is warming up or temporarily unavailable.' : `Request failed (${res.status})`)
    );
    err.status = res.status;
    err.code = data?.code || 'HTTP_ERROR';
    err.retryable = Boolean(data?.retryable || res.status >= 500);
    err.problem = data;
    throw err;
  }

  if (!isJson && options.expectJson !== false) {
    const err = new Error('Received unexpected non-JSON response from API.');
    err.status = res.status;
    err.code = 'INVALID_CONTENT_TYPE';
    err.retryable = true;
    throw err;
  }

  return data;
}

export async function bootstrapSession() {
  try {
    const csrf = await apiRequest('/api/v1/auth/csrf');
    if (csrf?.csrfToken) csrfToken = csrf.csrfToken;
  } catch {
    // Non-fatal in offline mode
  }
  try {
    const session = await apiRequest('/api/v1/auth/refresh', { method: 'POST' });
    if (session?.accessToken) {
      setAccessToken(session.accessToken);
      return session.user || null;
    }
  } catch {
    setAccessToken(null);
  }
  return null;
}

export const api = {
  getKitchens: (zone, vegOnly, signal) => {
    const p = new URLSearchParams();
    if (zone) p.set('zone', zone);
    if (vegOnly) p.set('vegOnly', 'true');
    return apiRequest(`/api/v1/kitchens?${p.toString()}`, { signal });
  },
  getKitchenMenu: (id, signal) => apiRequest(`/api/v1/kitchens/${encodeURIComponent(id)}/menu`, { signal }),
  updateMenuItem: (kitchenId, itemId, body) =>
    apiRequest(`/api/v1/kitchens/${encodeURIComponent(kitchenId)}/items/${encodeURIComponent(itemId)}`, {
      method: 'PATCH',
      body,
    }),
  search: ({ q, zone, diet, category, maxBudgetPaise }, signal) => {
    const p = new URLSearchParams();
    if (q) p.set('q', q);
    if (zone) p.set('zone', zone);
    if (diet) p.set('diet', diet);
    if (category) p.set('category', category);
    if (maxBudgetPaise) p.set('maxBudgetPaise', String(maxBudgetPaise));
    return apiRequest(`/api/v1/search?${p.toString()}`, { signal });
  },
  getProducts: () => apiRequest('/api/v1/products'),
  getRecipes: () => apiRequest('/api/v1/recipes'),
  getFeatured: () => apiRequest('/api/v1/featured'),
  login: async (username, password) => {
    const data = await apiRequest('/api/v1/auth/login', { method: 'POST', body: { username, password } });
    setAccessToken(data.accessToken);
    return data.user;
  },
  register: async (payload) => {
    const data = await apiRequest('/api/v1/auth/register', { method: 'POST', body: payload });
    setAccessToken(data.accessToken);
    return data.user;
  },
  logout: async () => {
    try {
      await apiRequest('/api/v1/auth/logout', { method: 'POST', expectJson: false });
    } finally {
      setAccessToken(null);
    }
  },
  requestOtp: (channel, target, purpose = 'LOGIN') =>
    apiRequest('/api/v1/auth/otp/request', { method: 'POST', body: { channel, target, purpose } }),
  verifyOtp: async (challengeId, code, name) => {
    const data = await apiRequest('/api/v1/auth/otp/verify', { method: 'POST', body: { challengeId, code, name } });
    if (data?.accessToken) setAccessToken(data.accessToken);
    return data;
  },
  forgotPassword: (identifier) =>
    apiRequest('/api/v1/auth/forgot-password', { method: 'POST', body: { identifier } }),
  phoneEmailStatus: () => apiRequest('/api/auth/phone-email/status'),
  startPhoneEmail: (destination = 'LOGIN') =>
    apiRequest('/api/auth/phone-email/start', { method: 'POST', body: { destination } }),
  getAddresses: () => apiRequest('/api/v1/me/addresses'),
  addAddress: (payload) => apiRequest('/api/v1/me/addresses', { method: 'POST', body: payload }),
  deleteAddress: (id) => apiRequest(`/api/v1/me/addresses/${id}`, { method: 'DELETE' }),
  createQuote: (payload) => apiRequest('/api/v1/quotes', { method: 'POST', body: payload }),
  placeOrder: (quoteId, paymentMethod, idempotencyKey) =>
    apiRequest('/api/v1/orders', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey || createIdempotencyKey() },
      body: { quoteId, paymentMethod },
    }),
  getMyOrders: () => apiRequest('/api/v1/me/orders'),
  getOperationsOrders: () => apiRequest('/api/v1/operations/orders'),
  transitionOrder: (orderId, status, note, cashCollected = false) =>
    apiRequest(`/api/v1/orders/${encodeURIComponent(orderId)}/transitions`, {
      method: 'POST',
      body: { status, note, cashCollected },
    }),
  subscribeNewsletter: (email) =>
    apiRequest('/api/v1/newsletter/subscribe', { method: 'POST', body: { email } }),
  submitContact: (payload) =>
    apiRequest('/api/v1/contact', { method: 'POST', body: payload }),
  assistantStatus: () => apiRequest('/api/v1/assistant/status'),
  assistantChat: (message, threadId) =>
    apiRequest('/api/v1/assistant/chat', { method: 'POST', body: { message, threadId } }),
  planMeals: (payload) =>
    apiRequest('/api/v1/assistant/plan', { method: 'POST', body: payload }),
  confirmProposal: (proposalId) =>
    apiRequest(`/api/v1/assistant/proposals/${encodeURIComponent(proposalId)}/confirm`, { method: 'POST' }),
  assistantFeedback: (payload) =>
    apiRequest('/api/v1/assistant/feedback', { method: 'POST', body: payload }),
};

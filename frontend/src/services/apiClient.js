import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || '';

const apiClient = axios.create({
  baseURL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
});

let cachedCsrfToken = null;
let unauthorizedHandler = null;

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = handler;
}

export function clearCsrfCache() {
  cachedCsrfToken = null;
}

function readCookie(name) {
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const match = document.cookie.match(new RegExp(`(?:^|; )${escaped}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

export async function ensureCsrfToken(forceRefresh = false) {
  if (!forceRefresh) {
    const cookieToken = readCookie('XSRF-TOKEN');
    if (cookieToken) {
      cachedCsrfToken = cookieToken;
      return cookieToken;
    }
    if (cachedCsrfToken) {
      return cachedCsrfToken;
    }
  }
  const response = await apiClient.get('/api/auth/csrf');
  cachedCsrfToken = response.data?.token || readCookie('XSRF-TOKEN');
  return cachedCsrfToken;
}

apiClient.interceptors.request.use(async (config) => {
  const method = (config.method || 'get').toLowerCase();
  const isMutating = ['post', 'put', 'delete', 'patch'].includes(method);
  if (isMutating) {
    const token = await ensureCsrfToken(false);
    if (token) {
      config.headers['X-XSRF-TOKEN'] = token;
    }
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    const requestUrl = error?.config?.url || '';
    const isAuthCheck = requestUrl.includes('/api/auth/me') || requestUrl.includes('/api/auth/login');
    if (status === 401 && !isAuthCheck && unauthorizedHandler) {
      clearCsrfCache();
      unauthorizedHandler();
    }
    return Promise.reject(error);
  }
);

export function extractErrorMessage(error, fallback = 'An unexpected error occurred.') {
  const data = error?.response?.data;
  if (data) {
    if (data.fieldErrors && typeof data.fieldErrors === 'object') {
      const firstErrors = Object.entries(data.fieldErrors)
        .map(([field, msg]) => `${field}: ${msg}`)
        .join(' • ');
      if (firstErrors) return firstErrors;
    }
    if (data.message) return data.message;
  }
  if (error?.message) return error.message;
  return fallback;
}

export default apiClient;

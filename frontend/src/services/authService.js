import apiClient, { clearCsrfCache, ensureCsrfToken } from './apiClient';

export async function fetchCsrf() {
  return ensureCsrfToken(true);
}

export async function login(email, password) {
  await ensureCsrfToken(true);
  const response = await apiClient.post('/api/auth/login', { email, password });
  // Session changes on login; refresh CSRF token for subsequent requests
  clearCsrfCache();
  await ensureCsrfToken(true);
  return response.data;
}

export async function getCurrentUser() {
  const response = await apiClient.get('/api/auth/me');
  return response.data;
}

export async function logout() {
  try {
    await apiClient.post('/api/auth/logout');
  } finally {
    clearCsrfCache();
  }
}

import axios, { AxiosInstance, AxiosError } from 'axios';

const API_BASE = (import.meta.env.VITE_API_BASE_URL || (import.meta.env.DEV ? 'http://localhost:8080' : '')).replace(/\/$/, '');

export const api: AxiosInstance = axios.create({
  baseURL: `${API_BASE}/api/v1`,
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('jwt_token');
  if (token && config.headers) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (r) => r,
  (err: AxiosError) => {
    if (err.response?.status === 401 && !err.config?.url?.startsWith('/auth/') && localStorage.getItem('jwt_token')) { localStorage.removeItem('jwt_token'); localStorage.removeItem('refresh_token'); window.dispatchEvent(new Event('pathwise:session-expired')); }
    const msg = (err.response?.data as { message?: string })?.message || err.message || 'Unknown error';
    console.error('API error:', msg, err.response?.status);
    return Promise.reject(err);
  }
);

import { store } from '../app/store';

export async function apiRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = store.getState().auth.token;
  const headers = new Headers(options.headers);
  if (!headers.has('Content-Type') && options.body) {
    headers.set('Content-Type', 'application/json');
  }
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(path, { ...options, headers });

  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    const raw = await response.text().catch(() => '');
    if (raw) {
      try {
        const err = JSON.parse(raw);
        message = err.message || err.detail || message;
      } catch {
        // Non-JSON response (e.g., Nginx 502 HTML page while backend is still starting)
        if (response.status === 502 || response.status === 503 || response.status === 504) {
          message = 'Service is starting up — please wait a moment and try again.';
        } else {
          message = raw.replace(/<[^>]*>/g, ' ').trim().slice(0, 160) || message;
        }
      }
    }
    throw new Error(message);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  const contentType = response.headers.get('content-type') || '';
  if (contentType.includes('application/json')) {
    return response.json() as Promise<T>;
  }
  return (await response.text()) as unknown as T;
}

export async function downloadInvoicePdf(invoiceId: string, invoiceNumber: string): Promise<void> {
  const token = store.getState().auth.token;
  const response = await fetch(`/api/invoices/${invoiceId}/pdf`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!response.ok) {
    throw new Error(`Failed to download PDF (${response.status})`);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `${invoiceNumber}.pdf`;
  link.click();
  URL.revokeObjectURL(url);
}

export function formatUsd(cents: number): string {
  return new Intl.NumberFormat('en-US', {
    style: 'currency',
    currency: 'USD',
  }).format((cents || 0) / 100);
}

export function formatNumber(value: number): string {
  return new Intl.NumberFormat('en-US').format(value || 0);
}

export function formatDate(iso?: string | null): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleDateString('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
}

export function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

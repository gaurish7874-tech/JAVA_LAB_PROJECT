// Thin client for the Java REST API (see coderev.web.WebServer).
async function request(path, options) {
  const res = await fetch(path, options);
  const isJson = (res.headers.get('content-type') || '').includes('json');
  const data = isJson ? await res.json() : null;
  if (!res.ok) throw new Error((data && data.error) || `Request failed (${res.status})`);
  return data;
}

const json = (method, body) => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body),
});

export const api = {
  dashboard: () => request('/api/dashboard'),
  analytics: () => request('/api/analytics'),
  problems: (f = {}) => {
    const q = new URLSearchParams(Object.entries(f).filter(([, v]) => v));
    return request('/api/problems?' + q);
  },
  addProblem: (p) => request('/api/problems', json('POST', p)),
  deleteProblem: (id) => request(`/api/problems/${id}`, { method: 'DELETE' }),
  revisions: (id) => request(`/api/problems/${id}/revisions`),
  recordRevision: (id, confidence, performance) =>
    request(`/api/problems/${id}/revisions`, json('POST', { confidence, performance })),
  importCsv: (text) => request('/api/import/csv', { method: 'POST', headers: { 'Content-Type': 'text/csv' }, body: text }),
  backup: () => request('/api/backup', { method: 'POST' }),
  topics: () => request('/api/topics'),
};

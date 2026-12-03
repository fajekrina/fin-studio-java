// Load test: listing widget, preview, dan 20 stream SSE paralel dengan LLM mock lambat (60 s).
// Jalankan di STAGING terhadap Python dan Java bergantian, LLM diarahkan ke WireMock dengan delay 60 s:
//   k6 run -e BASE_URL=https://<java-host> -e WIDGET_ID=<widget dengan versi> tools/loadtest/k6-fin-studio.js
// Bandingkan p95 per skenario dan pemakaian koneksi DB (metrik Hikari / pg_stat_activity) antara Python dan Java.
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL;
const WIDGET = __ENV.WIDGET_ID;

export const options = {
  scenarios: {
    listing: { executor: 'constant-vus', vus: 20, duration: '3m', exec: 'listing' },
    preview: { executor: 'constant-vus', vus: 10, duration: '3m', exec: 'preview' },
    sse: { executor: 'per-vu-iterations', vus: 20, iterations: 1, maxDuration: '5m', exec: 'sse' },
  },
  thresholds: {
    'http_req_failed{scenario:listing}': ['rate<0.01'],
    'http_req_duration{scenario:listing}': ['p(95)<500'],
    'http_req_duration{scenario:preview}': ['p(95)<800'],
    'checks{scenario:sse}': ['rate>0.99'],
  },
};

export function listing() {
  const res = http.get(`${BASE}/api/widgets/?page=1&page_size=20`);
  check(res, { 'listing 200': (r) => r.status === 200 });
}

export function preview() {
  const res = http.get(`${BASE}/widgets/${WIDGET}/preview?nama=Load`);
  check(res, { 'preview 200': (r) => r.status === 200 });
}

export function sse() {
  const res = http.post(`${BASE}/api/chat-sse/widgets/${WIDGET}/send`, JSON.stringify({ content: 'load test' }), {
    headers: { 'Content-Type': 'application/json' },
    timeout: '300s',
  });
  check(res, {
    'sse 201': (r) => r.status === 201,
    'sse selesai dengan [DONE]': (r) => r.body.endsWith('data: [DONE]\n\n'),
  });
}

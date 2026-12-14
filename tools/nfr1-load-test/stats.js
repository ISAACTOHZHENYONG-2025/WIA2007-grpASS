'use strict';
// Small helpers for the NFR1 load test: summary numbers and CSV rows. No Firebase here.

function percentile(sorted, p) {
  if (!sorted.length) return null;
  const i = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
  return sorted[i];
}

// values: latencies in ms (received only). missed: how many expected events never arrived.
function summarise(values, missed, limitMs = 5000) {
  const v = values.filter((x) => Number.isFinite(x)).sort((a, b) => a - b);
  const n = v.length;
  const mean = n ? v.reduce((a, b) => a + b, 0) / n : null;
  return {
    received: n,
    missed,
    meanMs: mean == null ? null : Math.round(mean),
    medianMs: percentile(v, 50),
    p95Ms: percentile(v, 95),
    worstMs: n ? v[n - 1] : null,
    underLimitPct: n + missed ? Math.round((v.filter((x) => x < limitMs).length / (n + missed)) * 1000) / 10 : null,
  };
}

function csvLine(values) {
  return values
    .map((x) => {
      if (x == null) return '';
      const s = String(x);
      return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
    })
    .join(',');
}

module.exports = { percentile, summarise, csvLine };

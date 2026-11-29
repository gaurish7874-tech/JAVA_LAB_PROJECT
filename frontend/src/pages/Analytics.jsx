import React from 'react';
import { api } from '../api.js';
import { ErrorBox, useLoad } from '../components/common.jsx';

function Bars({ items, max, color }) {
  return (
    <div className="bars">
      {items.map(([label, value]) => (
        <div className="barrow" key={label}>
          <span className="barlabel">{label}</span>
          <div className="bartrack"><div style={{ width: `${max ? (value / max) * 100 : 0}%`, background: color }} /></div>
          <b>{typeof value === 'number' && !Number.isInteger(value) ? value.toFixed(1) : value}</b>
        </div>
      ))}
    </div>
  );
}

export default function Analytics() {
  const { data, error, loading } = useLoad(api.analytics);
  if (loading) return <p className="muted">Loading...</p>;
  if (error) return <ErrorBox message={`Could not reach the backend: ${error}`} />;

  const diff = ['EASY', 'MEDIUM', 'HARD'].map((d) => [d, data.byDifficulty[d] || 0]);
  const conf = [1, 2, 3, 4, 5].map((c) => [`Level ${c}`, data.byConfidence[c] || 0]);
  const maxCount = Math.max(1, ...diff.map((x) => x[1]), ...conf.map((x) => x[1]));

  return (
    <>
      <div className="stats">
        <div className="stat"><b>{data.totalProblems}</b><span>Problems</span></div>
        <div className="stat warn"><b>{data.dueToday}</b><span>Due today</span></div>
        <div className="stat"><b>{data.totalRevisions}</b><span>Revisions</span></div>
        <div className="stat"><b>{data.weakestTopic || '-'}</b><span>Weakest topic</span></div>
      </div>
      <section className="card">
        <h3>Per-topic statistics</h3>
        <table>
          <thead><tr><th>Topic</th><th>Problems</th><th>Due</th><th>Average confidence</th></tr></thead>
          <tbody>
            {data.topics.map((t) => (
              <tr key={t.topic} className={t.topic === data.weakestTopic ? 'sel' : ''}>
                <td className="strong">{t.topic}{t.topic === data.weakestTopic && <span className="tag">weakest</span>}</td>
                <td>{t.count}</td>
                <td>{t.due}</td>
                <td>
                  <div className="bartrack inline"><div style={{ width: `${(t.averageConfidence / 5) * 100}%`, background: '#10b981' }} /></div>
                  {t.averageConfidence.toFixed(1)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
      <div className="two">
        <section className="card"><h3>By difficulty</h3><Bars items={diff} max={maxCount} color="#f59e0b" /></section>
        <section className="card"><h3>By confidence</h3><Bars items={conf} max={maxCount} color="#3b82f6" /></section>
      </div>
    </>
  );
}

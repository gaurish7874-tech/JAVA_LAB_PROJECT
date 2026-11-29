import React, { useState } from 'react';
import { api } from '../api.js';
import { Badge, Confidence, ErrorBox, RevisionModal, useLoad } from '../components/common.jsx';

const PARTS = [
  ['confidenceNeed', 'Confidence need', '#ef4444'],
  ['difficulty', 'Difficulty', '#f59e0b'],
  ['recency', 'Recency', '#3b82f6'],
  ['frequency', 'Frequency', '#8b5cf6'],
];

function ScoreBar({ breakdown, score }) {
  return (
    <div>
      <div className="scorebar">
        {PARTS.map(([k, label, color]) =>
          breakdown[k] > 0 ? (
            <span key={k} title={`${label}: ${breakdown[k].toFixed(1)}`}
              style={{ width: `${(breakdown[k] / score) * 100}%`, background: color }} />
          ) : null
        )}
      </div>
      <div className="legend">
        {PARTS.map(([k, label, color]) => (
          <span key={k}><i style={{ background: color }} />{label} {breakdown[k].toFixed(1)}</span>
        ))}
      </div>
    </div>
  );
}

export default function Dashboard({ onChange, goProblems }) {
  const { data, error, loading } = useLoad(api.dashboard);
  const [revising, setRevising] = useState(null);

  if (loading) return <p className="muted">Loading...</p>;
  if (error) return <ErrorBox message={`Could not reach the backend: ${error}`} />;
  const rec = data.recommendation;

  return (
    <>
      <div className="stats">
        <div className="stat"><b>{data.totalProblems}</b><span>Problems</span></div>
        <div className="stat warn"><b>{data.dueCount}</b><span>Due today</span></div>
        <div className="stat"><b>{data.totalRevisions}</b><span>Revisions</span></div>
        <div className="stat"><b>{data.weakestTopic || '-'}</b><span>Weakest topic</span></div>
      </div>

      {rec ? (
        <section className="card hero">
          <div className="eyebrow">Recommended next</div>
          <h2>{rec.title}</h2>
          <div className="meta">
            <span>{rec.platform}</span><span>{rec.topic}</span><Badge difficulty={rec.difficulty} />
            <Confidence level={rec.confidence} />
          </div>
          <div className="score">Priority score <b>{rec.score.toFixed(1)}</b></div>
          <ScoreBar breakdown={rec.breakdown} score={rec.score} />
          <p className="explain">{rec.explanation}</p>
          <button className="primary" onClick={() => setRevising(rec)}>Record revision</button>
        </section>
      ) : (
        <section className="card hero">
          <h2>Nothing due today</h2>
          <p className="muted">
            {data.totalProblems === 0 ? 'Add your first solved problem to get started.' : 'You are all caught up.'}
          </p>
          <button className="primary" onClick={goProblems}>Go to Problems</button>
        </section>
      )}

      {data.due.length > 0 && (
        <section className="card">
          <h3>Due for revision ({data.due.length})</h3>
          <table>
            <thead>
              <tr><th>Problem</th><th>Topic</th><th>Difficulty</th><th>Confidence</th><th>Due</th><th>Score</th><th /></tr>
            </thead>
            <tbody>
              {data.due.map((p) => (
                <tr key={p.id}>
                  <td className="strong">{p.title}</td>
                  <td>{p.topic}</td>
                  <td><Badge difficulty={p.difficulty} /></td>
                  <td><Confidence level={p.confidence} /></td>
                  <td>{p.nextRevision}</td>
                  <td title={p.explanation}><b>{p.score.toFixed(1)}</b></td>
                  <td><button className="small" onClick={() => setRevising(p)}>Revise</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}

      {revising && (
        <RevisionModal problem={revising} onClose={() => setRevising(null)}
          onSaved={() => { setRevising(null); onChange(); }} />
      )}
    </>
  );
}

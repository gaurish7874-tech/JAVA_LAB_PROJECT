import React, { useState } from 'react';
import { api } from '../api.js';
import { Badge, Confidence, ErrorBox, Modal, RevisionModal, useLoad } from '../components/common.jsx';

const today = () => new Date().toISOString().slice(0, 10);
const EMPTY = {
  title: '', platform: 'LeetCode', topic: '', difficulty: 'MEDIUM', confidence: 3,
  dateSolved: today(), approachNotes: '', url: '',
};

function AddModal({ onClose, onSaved }) {
  const [form, setForm] = useState(EMPTY);
  const [error, setError] = useState('');
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });
  const save = async () => {
    try {
      await api.addProblem({ ...form, confidence: Number(form.confidence) });
      onSaved();
    } catch (e) {
      setError(e.message);
    }
  };
  return (
    <Modal title="Add solved problem" onClose={onClose}>
      <div className="grid2">
        <label>Title<input value={form.title} onChange={set('title')} autoFocus /></label>
        <label>Platform<input value={form.platform} onChange={set('platform')} /></label>
        <label>Topic<input value={form.topic} onChange={set('topic')} placeholder="e.g. Dynamic Programming" /></label>
        <label>Difficulty
          <select value={form.difficulty} onChange={set('difficulty')}>
            <option>EASY</option><option>MEDIUM</option><option>HARD</option>
          </select>
        </label>
        <label>Confidence (1-5)<input type="number" min="1" max="5" value={form.confidence} onChange={set('confidence')} /></label>
        <label>Date solved<input type="date" max={today()} value={form.dateSolved} onChange={set('dateSolved')} /></label>
      </div>
      <label>URL (optional)<input value={form.url} onChange={set('url')} /></label>
      <label>Approach notes<textarea rows="3" value={form.approachNotes} onChange={set('approachNotes')} /></label>
      <ErrorBox message={error} />
      <div className="actions">
        <button className="ghost" onClick={onClose}>Cancel</button>
        <button className="primary" onClick={save}>Add problem</button>
      </div>
    </Modal>
  );
}

function ImportModal({ onClose, onImported }) {
  const [file, setFile] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState(null);
  // Refresh the lists only when the dialog closes, so the result stays visible.
  const close = () => { if (result && result.imported > 0) onImported(); else onClose(); };
  const upload = async () => {
    setError('');
    setBusy(true);
    try {
      const r = await api.importCsv(await file.text());
      setResult(r);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <Modal title="Import problems from CSV" onClose={close}>
      <p className="muted">
        Columns: <code>title, topic, difficulty, confidence</code> are required;
        <code> date_solved, platform, link, notes</code> are optional. Difficulty is EASY, MEDIUM or HARD,
        confidence is 1 to 5, date is like 2026-11-30. Due dates, scores and analytics are computed from these.
      </p>
      <p><a href="/api/import/template" download>Download sample template</a></p>
      <input type="file" accept=".csv,text/csv" onChange={(e) => { setFile(e.target.files[0] || null); setResult(null); }} />
      <ErrorBox message={error} />
      {result && (
        <div className="notice">
          Imported {result.imported} of {result.total} rows{result.rejected > 0 ? `, rejected ${result.rejected}` : ''}.
          {result.errors.length > 0 && (
            <ul className="history">
              {result.errors.map((e) => <li key={e.row}>Row {e.row}{e.title ? ` (${e.title})` : ''}: {e.message}</li>)}
            </ul>
          )}
        </div>
      )}
      <div className="actions">
        <button className="ghost" onClick={close}>{result ? 'Close' : 'Cancel'}</button>
        <button className="primary" disabled={!file || busy} onClick={upload}>{busy ? 'Importing...' : 'Import'}</button>
      </div>
    </Modal>
  );
}

export default function Problems({ onChange }) {
  const [filters, setFilters] = useState({ q: '', topic: '', difficulty: '' });
  const [reload, setReload] = useState(0);
  const { data, error, loading } = useLoad(() => api.problems(filters), [filters, reload]);
  const topics = useLoad(api.topics, [reload]);
  const [adding, setAdding] = useState(false);
  const [importing, setImporting] = useState(false);
  const [revising, setRevising] = useState(null);
  const [selected, setSelected] = useState(null);
  const [message, setMessage] = useState('');
  const [history, setHistory] = useState([]);

  const done = () => { setReload((r) => r + 1); onChange && onChange(); };
  const select = async (p) => {
    setSelected(p);
    try { setHistory(await api.revisions(p.id)); } catch { setHistory([]); }
  };
  const remove = async () => {
    if (!selected || !window.confirm(`Delete "${selected.title}" and its revision history?`)) return;
    try {
      await api.deleteProblem(selected.id);
      setSelected(null);
      setMessage(`Deleted "${selected.title}".`);
      done();
    } catch (e) { setMessage(e.message); }
  };
  const backup = async () => {
    try {
      const r = await api.backup();
      setMessage(`Backup written to ${r.path} (${r.problems} problems, ${r.revisions} revisions).`);
    } catch (e) { setMessage(e.message); }
  };

  return (
    <>
      <div className="toolbar">
        <input className="search" placeholder="Search title..." value={filters.q}
          onChange={(e) => setFilters({ ...filters, q: e.target.value })} />
        <select value={filters.topic} onChange={(e) => setFilters({ ...filters, topic: e.target.value })}>
          <option value="">All topics</option>
          {(topics.data || []).map((t) => <option key={t}>{t}</option>)}
        </select>
        <select value={filters.difficulty} onChange={(e) => setFilters({ ...filters, difficulty: e.target.value })}>
          <option value="">All difficulties</option>
          <option>EASY</option><option>MEDIUM</option><option>HARD</option>
        </select>
        <span className="spacer" />
        <button className="primary" onClick={() => setAdding(true)}>Add problem</button>
        <button disabled={!selected} onClick={() => setRevising(selected)}>Record revision</button>
        <button disabled={!selected} className="danger" onClick={remove}>Delete</button>
        <button onClick={() => setImporting(true)}>Import CSV</button>
        <a className="btn" href="/api/export/csv" download>Export CSV</a>
        <button onClick={backup}>Backup</button>
      </div>
      {message && <div className="notice" onClick={() => setMessage('')}>{message}</div>}
      {error && <ErrorBox message={error} />}
      <section className="card">
        {loading && !data ? <p className="muted">Loading...</p> : (
          <table className="selectable">
            <thead>
              <tr><th>Title</th><th>Topic</th><th>Difficulty</th><th>Confidence</th><th>Solved</th><th>Last revised</th><th>Next due</th><th>Revisions</th></tr>
            </thead>
            <tbody>
              {(data || []).map((p) => (
                <tr key={p.id} className={selected && selected.id === p.id ? 'sel' : ''} onClick={() => select(p)}>
                  <td className="strong">{p.title}</td>
                  <td>{p.topic}</td>
                  <td><Badge difficulty={p.difficulty} /></td>
                  <td><Confidence level={p.confidence} /></td>
                  <td>{p.dateSolved}</td>
                  <td>{p.lastRevised || '-'}</td>
                  <td>{p.nextRevision}</td>
                  <td>{p.revisionCount}</td>
                </tr>
              ))}
              {data && data.length === 0 && <tr><td colSpan="8" className="muted center">No problems match.</td></tr>}
            </tbody>
          </table>
        )}
      </section>

      {selected && (
        <section className="card">
          <h3>{selected.title}</h3>
          <p className="muted">{selected.platform} · {selected.topic}{selected.url && <> · <a href={selected.url} target="_blank" rel="noreferrer">link</a></>}</p>
          <p>{selected.approachNotes || <span className="muted">No approach notes.</span>}</p>
          <h4>Revision history</h4>
          {history.length === 0 ? <p className="muted">Not revised yet.</p> : (
            <ul className="history">
              {history.map((r) => (
                <li key={r.id}>#{r.revisionNumber} on {r.revisedAt.slice(0, 10)}: confidence {r.previousConfidence ?? '-'} → {r.newConfidence}, performance {r.performancePercent}%</li>
              ))}
            </ul>
          )}
        </section>
      )}

      {adding && <AddModal onClose={() => setAdding(false)} onSaved={() => { setAdding(false); done(); }} />}
      {importing && <ImportModal onClose={() => setImporting(false)} onImported={() => { setImporting(false); done(); }} />}
      {revising && <RevisionModal problem={revising} onClose={() => setRevising(null)}
        onSaved={() => { setRevising(null); setSelected(null); done(); }} />}
    </>
  );
}

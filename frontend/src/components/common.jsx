import React, { useEffect, useState } from 'react';
import { api } from '../api.js';

export function useLoad(fn, deps = []) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  useEffect(() => {
    let alive = true;
    setState((s) => ({ ...s, loading: true }));
    fn()
      .then((data) => alive && setState({ data, error: null, loading: false }))
      .catch((error) => alive && setState({ data: null, error: error.message, loading: false }));
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return state;
}

export function Badge({ difficulty }) {
  return <span className={`badge ${difficulty.toLowerCase()}`}>{difficulty}</span>;
}

export function Confidence({ level }) {
  return (
    <span className="conf" title={`Confidence ${level} / 5`}>
      {[1, 2, 3, 4, 5].map((i) => (
        <i key={i} className={i <= level ? 'on' : ''} />
      ))}
    </span>
  );
}

export function Modal({ title, onClose, children }) {
  return (
    <div className="overlay" onMouseDown={onClose}>
      <div className="modal" onMouseDown={(e) => e.stopPropagation()}>
        <h2>{title}</h2>
        {children}
      </div>
    </div>
  );
}

export function ErrorBox({ message }) {
  return message ? <div className="error">{message}</div> : null;
}

export function RevisionModal({ problem, onClose, onSaved }) {
  const [confidence, setConfidence] = useState(Math.min(5, problem.confidence + 1));
  const [performance, setPerformance] = useState(70);
  const [error, setError] = useState('');
  const save = async () => {
    try {
      await api.recordRevision(problem.id, Number(confidence), Number(performance));
      onSaved();
    } catch (e) {
      setError(e.message);
    }
  };
  return (
    <Modal title={`Record revision: ${problem.title}`} onClose={onClose}>
      <label>
        New confidence (1-5)
        <input type="number" min="1" max="5" value={confidence} onChange={(e) => setConfidence(e.target.value)} />
      </label>
      <label>
        Performance: {performance}%
        <input type="range" min="0" max="100" value={performance} onChange={(e) => setPerformance(e.target.value)} />
      </label>
      <ErrorBox message={error} />
      <div className="actions">
        <button className="ghost" onClick={onClose}>Cancel</button>
        <button className="primary" onClick={save}>Save revision</button>
      </div>
    </Modal>
  );
}

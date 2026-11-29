import React, { useState } from 'react';
import Dashboard from './pages/Dashboard.jsx';
import Problems from './pages/Problems.jsx';
import Analytics from './pages/Analytics.jsx';

const TABS = ['Dashboard', 'Problems', 'Analytics'];

export default function App() {
  const initial = TABS.find((t) => t.toLowerCase() === window.location.hash.slice(1)) || 'Dashboard';
  const [tab, setTab] = useState(initial);
  const [version, setVersion] = useState(0); // bump to make pages reload after a change
  const refresh = () => setVersion((v) => v + 1);
  const go = (t) => {
    window.location.hash = t.toLowerCase();
    setTab(t);
  };

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="logo">&lt;/&gt;</span> CodeRev
          <span className="tagline">Smart revision tracker</span>
        </div>
        <nav>
          {TABS.map((t) => (
            <button key={t} className={t === tab ? 'tab active' : 'tab'} onClick={() => go(t)}>
              {t}
            </button>
          ))}
        </nav>
      </header>
      <main>
        {tab === 'Dashboard' && <Dashboard key={version} onChange={refresh} goProblems={() => go('Problems')} />}
        {tab === 'Problems' && <Problems key={version} onChange={refresh} />}
        {tab === 'Analytics' && <Analytics key={version} />}
      </main>
    </div>
  );
}

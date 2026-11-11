import React, { useState } from 'react';
import { createRoot } from 'react-dom/client';
import { loadRecords, requiresToken } from './records.js';

function App() {
  const [token, setToken] = useState('');
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function load(page) {
    setBusy(true);
    setError('');
    try {
      setResult(await loadRecords(page, token));
    } catch (failure) {
      setResult(null);
      setError(failure.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main>
      <h1>示例记录</h1>
      {requiresToken && (
        <label>
          访问令牌 <input type="password" autoComplete="off" value={token} onChange={(e) => setToken(e.target.value)} />
        </label>
      )}
      <button disabled={busy} onClick={() => load(1)}>查询</button>
      {error && <p role="alert">{error}</p>}
      {result && (
        <>
          <ul>{result.list.map((item) => <li key={item.id}>{item.name} · {item.id}</li>)}</ul>
          <button disabled={busy || result.pageNum <= 1} onClick={() => load(result.pageNum - 1)}>上一页</button>
          <button disabled={busy || result.pageNum * result.pageSize >= result.total} onClick={() => load(result.pageNum + 1)}>下一页</button>
        </>
      )}
    </main>
  );
}

createRoot(document.getElementById('app')).render(<App />);

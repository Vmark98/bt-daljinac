import React, { useRef, useState } from 'react';
import { startBluetoothHid, sendTouch, sendKey, sendText } from './bluetoothBridge';

export default function App() {
  const [status, setStatus] = useState('Nije pokrenuto');
  const [text, setText] = useState('');
  const lastPos = useRef<{ x: number; y: number } | null>(null);
  const moved = useRef(false);

  async function handleStart() {
    try {
      await startBluetoothHid();
      setStatus('Spremno — upari BT Daljinac na drugom telefonu');
    } catch (e) {
      setStatus('Greška: ' + String(e));
    }
  }

  function onTouchStart(e: React.TouchEvent) {
    const t = e.touches[0];
    lastPos.current = { x: t.clientX, y: t.clientY };
    moved.current = false;
  }

  function onTouchMove(e: React.TouchEvent) {
    if (!lastPos.current) return;
    const t = e.touches[0];
    const dx = (t.clientX - lastPos.current.x) * 1.5;
    const dy = (t.clientY - lastPos.current.y) * 1.5;
    if (Math.abs(dx) > 1 || Math.abs(dy) > 1) {
      moved.current = true;
      lastPos.current = { x: t.clientX, y: t.clientY };
      sendTouch(dx, dy, false);
    }
  }

  function onTouchEnd() {
    if (!moved.current) sendTouch(0, 0, true);
    lastPos.current = null;
  }

  async function handleSendText() {
    if (!text.trim()) return;
    await sendText(text);
    setText('');
  }

  return (
    <div style={{ minHeight: '100vh', background: '#0f172a', color: '#f8fafc', padding: 16, fontFamily: 'sans-serif', display: 'flex', flexDirection: 'column', gap: 12 }}>
      <h2 style={{ margin: 0 }}>BT Daljinac</h2>
      <button onClick={handleStart} style={{ padding: 12, borderRadius: 10, border: 'none', background: '#22c55e', color: '#052e16', fontWeight: 700 }}>
        Pokreni Bluetooth HID
      </button>
      <div style={{ fontSize: 13, color: '#cbd5e1' }}>{status}</div>

      <div
        onTouchStart={onTouchStart}
        onTouchMove={onTouchMove}
        onTouchEnd={onTouchEnd}
        style={{ flex: 1, minHeight: 240, background: '#1e293b', borderRadius: 14, display: 'flex', alignItems: 'center', justifyContent: 'center', color: '#94a3b8', touchAction: 'none', userSelect: 'none' }}
      >
        Tačped (prevuci za kursor, dodirni za klik)
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 8 }}>
        <button onClick={() => sendKey('back')} style={btn}>Nazad</button>
        <button onClick={() => sendKey('home')} style={btn}>Početna</button>
        <button onClick={() => sendKey('mute')} style={btn}>Mute</button>
        <button onClick={() => sendKey('volDown')} style={btn}>Zvuk -</button>
        <button onClick={() => sendKey('playPause')} style={btn}>Pusti/Pauza</button>
        <button onClick={() => sendKey('volUp')} style={btn}>Zvuk +</button>
      </div>

      <div style={{ display: 'flex', gap: 8 }}>
        <input
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder="Tekst za slanje..."
          style={{ flex: 1, padding: 12, borderRadius: 10, border: '1px solid #334155', background: '#1e293b', color: '#fff' }}
        />
        <button onClick={handleSendText} style={{ ...btn, background: '#3b82f6' }}>Pošalji</button>
      </div>
    </div>
  );
}

const btn: React.CSSProperties = {
  padding: 12,
  borderRadius: 10,
  border: 'none',
  background: '#334155',
  color: '#f8fafc',
  fontWeight: 600,
};

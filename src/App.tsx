import React, { useEffect, useRef, useState } from 'react';
import {
  BtDevice,
  startBluetoothHid,
  getPairedDevices,
  scanDevices,
  connectDevice,
  onDeviceFound,
  onConnectionState,
  onAppStatus,
  sendTouch,
  sendKey,
  sendText,
} from './bluetoothBridge';

export default function App() {
  const [status, setStatus] = useState('Nije pokrenuto');
  const [devices, setDevices] = useState<BtDevice[]>([]);
  const [showList, setShowList] = useState(false);
  const [text, setText] = useState('');
  const lastPos = useRef<{ x: number; y: number } | null>(null);
  const moved = useRef(false);

  useEffect(() => {
    const offFound = onDeviceFound((dev) => {
      setDevices((prev) =>
        prev.some((d) => d.address === dev.address) ? prev : [...prev, dev]
      );
    });
    const offConn = onConnectionState((st) => {
      setStatus(st.connected ? `Povezano: ${st.name || 'Telefon'}` : 'Veza prekinuta');
    });
    const offApp = onAppStatus((st) => {
      if (st.registered) {
        setStatus('HID aktivan — izaberi telefon sa liste');
      } else {
        setStatus('HID nije uspeo da se registruje na ovom telefonu');
      }
    });
    return () => {
      offFound();
      offConn();
      offApp();
    };
  }, []);

  async function handleStart() {
    try {
      await startBluetoothHid();
      const paired = await getPairedDevices();
      setDevices(paired);
      setShowList(true);
      setStatus('HID pokrenut — izaberi ili pretraži telefon');
    } catch (e) {
      setStatus('Greška: ' + String(e));
    }
  }

  async function handleScan() {
    try {
      await startBluetoothHid();
      const paired = await getPairedDevices();
      setDevices(paired);
      setShowList(true);
      setStatus('Tražim Bluetooth uređaje u blizini...');
      await scanDevices();
    } catch (e) {
      setStatus('Greška pretrage: ' + String(e));
    }
  }

  async function handleConnect(dev: BtDevice) {
    try {
      setStatus(`Povezujem se sa ${dev.name}...`);
      const res = await connectDevice(dev.address);
      if (res.bonding) {
        setStatus(`Potvrdi uparivanje na oba telefona (${dev.name})`);
      } else {
        setShowList(false);
      }
    } catch (e) {
      setStatus('Greška povezivanja: ' + String(e));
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
    <div style={{ minHeight: '100vh', boxSizing: 'border-box', background: '#0f172a', color: '#f8fafc', padding: '16px 16px 56px 16px', fontFamily: 'sans-serif', display: 'flex', flexDirection: 'column', gap: 10 }}>
      <h2 style={{ margin: 0 }}>BT Daljinac</h2>

      <div style={{ display: 'flex', gap: 8 }}>
        <button onClick={handleStart} style={{ flex: 1, padding: 12, borderRadius: 10, border: 'none', background: '#22c55e', color: '#052e16', fontWeight: 700 }}>
          Pokreni HID
        </button>
        <button onClick={handleScan} style={{ flex: 1, padding: 12, borderRadius: 10, border: 'none', background: '#3b82f6', color: '#fff', fontWeight: 700 }}>
          Pretraži uređaje
        </button>
      </div>

      <div style={{ fontSize: 13, color: '#cbd5e1' }}>{status}</div>

      {showList && (
        <div style={{ maxHeight: 170, overflowY: 'auto', background: '#1e293b', borderRadius: 12, padding: 8, display: 'flex', flexDirection: 'column', gap: 6 }}>
          {devices.length === 0 && (
            <div style={{ fontSize: 13, color: '#94a3b8', padding: 6 }}>
              Nema pronađenih uređaja (uključi vidljivost Bluetooth-a na drugom telefonu)
            </div>
          )}
          {devices.map((d) => (
            <button
              key={d.address}
              onClick={() => handleConnect(d)}
              style={{ textAlign: 'left', padding: 10, borderRadius: 8, border: 'none', background: '#334155', color: '#f8fafc', display: 'flex', justifyContent: 'space-between' }}
            >
              <span>{d.name}</span>
              <span style={{ fontSize: 12, color: '#93c5fd' }}>{d.paired ? 'Uparen' : 'Poveži'}</span>
            </button>
          ))}
        </div>
      )}

      <div
        onTouchStart={onTouchStart}
        onTouchMove={onTouchMove}
        onTouchEnd={onTouchEnd}
        style={{ flex: 1, minHeight: 200, background: '#1e293b', borderRadius: 14, display: 'flex', alignItems: 'center', justifyContent: 'center', color: '#94a3b8', touchAction: 'none', userSelect: 'none' }}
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

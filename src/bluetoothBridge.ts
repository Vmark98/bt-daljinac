import { Capacitor, registerPlugin } from '@capacitor/core';

export interface BtDevice {
  name: string;
  address: string;
  paired: boolean;
}

interface HidRemoteNative {
  startHid(): Promise<{ ready: boolean }>;
  getPairedDevices(): Promise<{ devices: BtDevice[] }>;
  scanDevices(): Promise<{ scanning: boolean }>;
  connect(options: { address: string }): Promise<{ connecting: boolean; bonding?: boolean }>;
  sendMouse(options: { buttons: number; dx: number; dy: number; wheel?: number }): Promise<void>;
  sendMedia(options: { code: number }): Promise<void>;
  sendKey(options: { modifier?: number; keyCode: number }): Promise<void>;
  addListener(event: string, cb: (data: any) => void): Promise<{ remove: () => void }>;
}

const HidRemote = registerPlugin<HidRemoteNative>('HidRemote');
const isNative = Capacitor.isNativePlatform();

const CHAR_TO_HID: Record<string, [number, number]> = {
  a: [0, 0x04], b: [0, 0x05], c: [0, 0x06], d: [0, 0x07], e: [0, 0x08],
  f: [0, 0x09], g: [0, 0x0a], h: [0, 0x0b], i: [0, 0x0c], j: [0, 0x0d],
  k: [0, 0x0e], l: [0, 0x0f], m: [0, 0x10], n: [0, 0x11], o: [0, 0x12],
  p: [0, 0x13], q: [0, 0x14], r: [0, 0x15], s: [0, 0x16], t: [0, 0x17],
  u: [0, 0x18], v: [0, 0x19], w: [0, 0x1a], x: [0, 0x1b], y: [0, 0x1c],
  z: [0, 0x1d],
  '1': [0, 0x1e], '2': [0, 0x1f], '3': [0, 0x20], '4': [0, 0x21], '5': [0, 0x22],
  '6': [0, 0x23], '7': [0, 0x24], '8': [0, 0x25], '9': [0, 0x26], '0': [0, 0x27],
  ' ': [0, 0x2c], '\n': [0, 0x28], '.': [0, 0x37], ',': [0, 0x36], '-': [0, 0x2d],
};

const normalizeSerbian = (text: string) =>
  text
    .replace(/č|ć/gi, (m) => (m === m.toUpperCase() ? 'C' : 'c'))
    .replace(/š/gi, (m) => (m === m.toUpperCase() ? 'S' : 's'))
    .replace(/ž/gi, (m) => (m === m.toUpperCase() ? 'Z' : 'z'))
    .replace(/đ/gi, (m) => (m === m.toUpperCase() ? 'DJ' : 'dj'));

export async function startBluetoothHid() {
  if (!isNative) return { ready: true };
  return HidRemote.startHid();
}

export async function getPairedDevices(): Promise<BtDevice[]> {
  if (!isNative) return [];
  const res = await HidRemote.getPairedDevices();
  return res.devices || [];
}

export async function scanDevices() {
  if (!isNative) return { scanning: false };
  return HidRemote.scanDevices();
}

export async function connectDevice(address: string) {
  if (!isNative) return { connecting: false };
  return HidRemote.connect({ address });
}

export function onDeviceFound(cb: (device: BtDevice) => void) {
  if (!isNative) return () => {};
  const sub = HidRemote.addListener('deviceFound', cb);
  return () => {
    sub.then((s) => s.remove());
  };
}

export function onConnectionState(cb: (state: { connected: boolean; name?: string }) => void) {
  if (!isNative) return () => {};
  const sub = HidRemote.addListener('connectionState', cb);
  return () => {
    sub.then((s) => s.remove());
  };
}

export function onAppStatus(cb: (state: { registered: boolean }) => void) {
  if (!isNative) return () => {};
  const sub = HidRemote.addListener('appStatus', cb);
  return () => {
    sub.then((s) => s.remove());
  };
}

export async function sendTouch(dx: number, dy: number, leftClick = false, wheel = 0) {
  if (!isNative) return;
  await HidRemote.sendMouse({
    buttons: leftClick ? 1 : 0,
    dx: Math.round(dx),
    dy: Math.round(dy),
    wheel: Math.round(wheel),
  });
  if (leftClick) {
    await HidRemote.sendMouse({ buttons: 0, dx: 0, dy: 0, wheel: 0 });
  }
}

export async function sendKey(action: 'back' | 'home' | 'playPause' | 'volUp' | 'volDown' | 'mute') {
  if (!isNative) return;
  if (action === 'back') return HidRemote.sendKey({ keyCode: 0x29 });
  if (action === 'home') return HidRemote.sendMedia({ code: 0x0223 });
  if (action === 'playPause') return HidRemote.sendMedia({ code: 0x00cd });
  if (action === 'volUp') return HidRemote.sendMedia({ code: 0x00e9 });
  if (action === 'volDown') return HidRemote.sendMedia({ code: 0x00ea });
  if (action === 'mute') return HidRemote.sendMedia({ code: 0x00e2 });
}

export async function sendText(rawText: string) {
  if (!isNative) return;
  const clean = normalizeSerbian(rawText);
  for (const ch of clean) {
    const lower = ch.toLowerCase();
    const entry = CHAR_TO_HID[lower];
    if (!entry) continue;
    const isUpper = ch !== lower && /[a-z]/.test(lower);
    await HidRemote.sendKey({
      modifier: isUpper ? 0x02 : entry[0],
      keyCode: entry[1],
    });
  }
}

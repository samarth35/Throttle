import { useCallback, useEffect, useRef, useState } from 'react';
import type { LiveSnapshot } from '../types/f1';

export type WsConnectionState = 'connecting' | 'connected' | 'reconnecting';

export function useLiveStream(throttleMs = 0) {
  const [snapshot, setSnapshot] = useState<LiveSnapshot | null>(null);
  const [wsState, setWsState] = useState<WsConnectionState>('connecting');
  const [selectedDrivers, setSelectedDrivers] = useState<string[]>([]);
  const wsRef = useRef<WebSocket | null>(null);
  const selectedRef = useRef<string[]>([]);
  const throttleMsRef = useRef<number>(throttleMs);
  const lastEmitRef = useRef<number>(0);

  useEffect(() => {
    throttleMsRef.current = throttleMs;
  }, [throttleMs]);

  useEffect(() => {
    selectedRef.current = selectedDrivers;
  }, [selectedDrivers]);

  const fetchSnapshot = useCallback(async (driversOverride?: string[]) => {
    const activeDrivers = driversOverride ?? selectedRef.current;
    const query = activeDrivers.length > 0 ? `?drivers=${encodeURIComponent(activeDrivers.join(','))}` : '';
    const res = await fetch(`/api/v1/live/snapshot${query}`);
    if (!res.ok) return null;
    const data = (await res.json()) as LiveSnapshot;
    setSnapshot(data);
    if (selectedRef.current.length === 0 && data.selected_drivers?.length) {
      setSelectedDrivers(data.selected_drivers.slice(0, 2));
    }
    return data;
  }, []);

  // Bootstrap immediately via REST while WS connects
  useEffect(() => {
    let active = true;
    fetchSnapshot()
      .then((data) => {
        if (!active || !data) return;
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [fetchSnapshot]);

  // Auto-reconnecting WebSocket feed with automatic REST polling fallback (e.g. serverless hosts)
  useEffect(() => {
    let disposed = false;
    let retryTimer: number | undefined;
    let pollTimer: number | undefined;
    let retryDelay = 1000;
    let wsFailCount = 0;
    let wsEverOpened = false;

    const startPolling = () => {
      if (disposed || pollTimer !== undefined) return;
      setWsState('connected');
      const intervalMs = Math.max(1500, throttleMsRef.current || 1500);
      pollTimer = window.setInterval(() => {
        if (disposed) return;
        fetchSnapshot()
          .then((data) => {
            if (!disposed && data) setWsState('connected');
          })
          .catch(() => {});
      }, intervalMs);
    };

    const connect = () => {
      if (disposed) return;
      const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
      const url = `${proto}//${window.location.host}/ws/live`;
      setWsState((prev) => (prev === 'connected' ? 'reconnecting' : 'connecting'));

      const ws = new WebSocket(url);
      wsRef.current = ws;

      ws.onopen = () => {
        wsEverOpened = true;
        wsFailCount = 0;
        retryDelay = 1000;
        setWsState('connected');
        if (selectedRef.current.length > 0) {
          ws.send(JSON.stringify({ action: 'select_telemetry', drivers: selectedRef.current }));
        }
      };

      ws.onmessage = (event) => {
        try {
          const msg = JSON.parse(event.data);
          if ((msg.type === 'snapshot' || msg.type === 'tick') && msg.data) {
            const minGap = throttleMsRef.current;
            const now = performance.now();
            if (msg.type === 'tick' && minGap > 0 && now - lastEmitRef.current < minGap) {
              return;
            }
            lastEmitRef.current = now;
            setSnapshot(msg.data as LiveSnapshot);
            if (selectedRef.current.length === 0 && msg.data.selected_drivers?.length) {
              setSelectedDrivers(msg.data.selected_drivers.slice(0, 2));
            }
          }
        } catch {
          // ignore malformed frame
        }
      };

      ws.onclose = () => {
        if (disposed) return;
        wsFailCount += 1;
        if (!wsEverOpened && wsFailCount >= 2) {
          startPolling();
          return;
        }
        setWsState('reconnecting');
        retryTimer = window.setTimeout(connect, retryDelay);
        retryDelay = Math.min(8000, retryDelay * 1.5);
      };

      ws.onerror = () => {
        ws.close();
      };
    };

    connect();
    return () => {
      disposed = true;
      if (retryTimer) window.clearTimeout(retryTimer);
      if (pollTimer) window.clearInterval(pollTimer);
      wsRef.current?.close();
    };
  }, [fetchSnapshot]);

  const toggleDriverTelemetry = useCallback((racingNumber: string) => {
    setSelectedDrivers((prev) => {
      let next: string[];
      if (prev.includes(racingNumber)) {
        next = prev.filter((n) => n !== racingNumber);
      } else if (prev.length >= 2) {
        next = [prev[1], racingNumber];
      } else {
        next = [...prev, racingNumber];
      }
      if (wsRef.current?.readyState === WebSocket.OPEN) {
        wsRef.current.send(JSON.stringify({ action: 'select_telemetry', drivers: next }));
      } else {
        fetchSnapshot(next).catch(() => {});
      }
      return next;
    });
  }, [fetchSnapshot]);

  const selectTelemetryPair = useCallback((drivers: string[]) => {
    const next = drivers.slice(0, 2);
    setSelectedDrivers(next);
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ action: 'select_telemetry', drivers: next }));
    } else {
      fetchSnapshot(next).catch(() => {});
    }
  }, [fetchSnapshot]);

  const setMode = useCallback(async (mode: string, circuitId?: string) => {
    const payload = { mode, ...(circuitId ? { circuit_id: circuitId } : {}) };
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ action: 'set_mode', ...payload }));
      return;
    }
    const res = await fetch('/api/v1/live/mode', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    if (res.ok) setSnapshot(await res.json());
  }, []);

  const setCircuit = useCallback(async (circuitId: string) => {
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ action: 'set_mode', mode: 'simulator', circuit_id: circuitId }));
      return;
    }
    const res = await fetch('/api/v1/live/mode', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ mode: 'simulator', circuit_id: circuitId }),
    });
    if (res.ok) setSnapshot(await res.json());
  }, []);

  const toggleRecording = useCallback(async (enabled: boolean) => {
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ action: 'toggle_recording', enabled }));
      return;
    }
    const res = await fetch('/api/v1/live/mode', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ recording: enabled }),
    });
    if (res.ok) setSnapshot(await res.json());
  }, []);

  return {
    snapshot,
    wsState,
    selectedDrivers,
    toggleDriverTelemetry,
    selectTelemetryPair,
    setMode,
    setCircuit,
    toggleRecording,
  };
}

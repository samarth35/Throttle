import { useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Check,
  ChevronDown,
  ChevronUp,
  Copy,
  FileText,
  Mic,
  Pause,
  Play,
  Volume2,
} from 'lucide-react';
import type { RaceControlItem, TeamRadioItem } from '../types/f1';
import { DriverAvatar } from './F1Media';

interface RaceControlFeedProps {
  messages: RaceControlItem[];
  radio: TeamRadioItem[];
}

const TRANSCRIPT_STORAGE_KEY = 'throttle:radio_transcripts:v1';

function loadSavedTranscripts(): Record<string, string> {
  try {
    const raw = localStorage.getItem(TRANSCRIPT_STORAGE_KEY);
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

function flagColor(flag?: string | null, category?: string | null) {
  const f = (flag || category || 'INFO').toUpperCase();
  if (f.includes('RED')) return 'border-l-red-500 bg-red-500/15 text-red-200';
  if (f.includes('YELLOW') || f.includes('SC') || f.includes('SAFETY')) {
    return 'border-l-amber-400 bg-amber-400/15 text-amber-200';
  }
  if (f.includes('GREEN') || f.includes('ENABLE')) return 'border-l-emerald-400 bg-emerald-400/15 text-emerald-200';
  return 'border-l-white/40 bg-white/[0.04] text-white/80';
}

function radioKey(item: TeamRadioItem): string {
  return item.path || `${item.racing_number}-${item.utc}`;
}

export function RaceControlFeed({ messages, radio }: RaceControlFeedProps) {
  const [rcExpanded, setRcExpanded] = useState(true);
  const [radioExpanded, setRadioExpanded] = useState(true);
  const [transcripts, setTranscripts] = useState<Record<string, string>>(loadSavedTranscripts);
  const [transcribingKey, setTranscribingKey] = useState<string | null>(null);
  const [listeningKey, setListeningKey] = useState<string | null>(null);
  const [editingKey, setEditingKey] = useState<string | null>(null);
  const [draftText, setDraftText] = useState('');
  const [statusNotes, setStatusNotes] = useState<Record<string, string>>({});
  const [playingKey, setPlayingKey] = useState<string | null>(null);
  const [playbackRate, setPlaybackRate] = useState<1 | 1.25>(1);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);
  const audioRefs = useRef<Record<string, HTMLAudioElement | null>>({});
  const recognitionRef = useRef<any>(null);

  useEffect(() => {
    try {
      localStorage.setItem(TRANSCRIPT_STORAGE_KEY, JSON.stringify(transcripts));
    } catch {
      // ignore storage errors
    }
  }, [transcripts]);

  useEffect(() => {
    return () => {
      try {
        recognitionRef.current?.stop?.();
      } catch {
        // ignore cleanup error
      }
    };
  }, []);

  const saveTranscript = (key: string, text: string) => {
    setTranscripts((prev) => ({ ...prev, [key]: text }));
    setStatusNotes((prev) => {
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const togglePlay = (key: string) => {
    const el = audioRefs.current[key];
    if (!el) return;
    if (playingKey === key && !el.paused) {
      el.pause();
      setPlayingKey(null);
      return;
    }
    Object.entries(audioRefs.current).forEach(([k, a]) => {
      if (k !== key && a && !a.paused) a.pause();
    });
    el.playbackRate = playbackRate;
    el.play().catch(() => {});
    setPlayingKey(key);
  };

  const toggleRate = () => {
    const nextRate: 1 | 1.25 = playbackRate === 1 ? 1.25 : 1;
    setPlaybackRate(nextRate);
    Object.values(audioRefs.current).forEach((el) => {
      if (el) el.playbackRate = nextRate;
    });
  };

  const startLiveCaption = (item: TeamRadioItem) => {
    const key = radioKey(item);
    const SpeechRec = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
    if (!SpeechRec) {
      setEditingKey(key);
      setDraftText(transcripts[key] || item.transcript || '');
      setStatusNotes((prev) => ({
        ...prev,
        [key]: 'Browser speech recognition unavailable here — type pit-wall note directly.',
      }));
      return;
    }

    if (listeningKey === key) {
      try {
        recognitionRef.current?.stop?.();
      } catch {
        // ignore
      }
      setListeningKey(null);
      return;
    }

    try {
      recognitionRef.current?.stop?.();
    } catch {
      // ignore
    }

    const rec = new SpeechRec();
    rec.lang = 'en-US';
    rec.interimResults = true;
    rec.continuous = false;
    rec.onresult = (ev: any) => {
      let combined = '';
      for (let i = 0; i < ev.results.length; i += 1) {
        combined += ev.results[i][0].transcript;
      }
      if (combined.trim()) {
        saveTranscript(key, combined.trim());
      }
    };
    rec.onerror = () => {
      setListeningKey(null);
    };
    rec.onend = () => {
      setListeningKey(null);
    };
    recognitionRef.current = rec;
    setListeningKey(key);
    rec.start();

    // Auto-play the audio clip if not currently playing so mic/speaker can capture it
    const el = audioRefs.current[key];
    if (el && el.paused) {
      el.playbackRate = playbackRate;
      el.play().catch(() => {});
      setPlayingKey(key);
    }
  };

  const handleTranscribe = async (item: TeamRadioItem) => {
    const key = radioKey(item);
    if (!item.audio_url) {
      setEditingKey(key);
      setDraftText(transcripts[key] || item.transcript || '');
      return;
    }
    setTranscribingKey(key);
    try {
      const res = await fetch('/api/v1/radio/transcribe', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          audio_url: item.audio_url,
          racing_number: item.racing_number,
          tla: item.tla,
        }),
      });
      const data = await res.json();
      if (data?.status === 'ok' && data?.transcript) {
        saveTranscript(key, data.transcript);
      } else {
        setStatusNotes((prev) => ({
          ...prev,
          [key]: data?.note || 'Use Live Caption while playing or add a quick note.',
        }));
      }
    } catch {
      setStatusNotes((prev) => ({
        ...prev,
        [key]: 'Server transcription unavailable — use Live Caption or add a note.',
      }));
    } finally {
      setTranscribingKey(null);
    }
  };

  const copyTranscript = (key: string, text: string) => {
    navigator.clipboard?.writeText(text).catch(() => {});
    setCopiedKey(key);
    window.setTimeout(() => setCopiedKey(null), 1500);
  };

  return (
    <div className="grid grid-cols-1 gap-4">
      {/* Collapsible FIA Race Control */}
      <div className="liquid-surface rounded-3xl overflow-hidden">
        <div className="flex items-center justify-between border-b border-white/10 px-5 py-3">
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 text-amber-300" />
            <h2 className="font-display text-sm font-bold text-white">FIA race control</h2>
          </div>
          <div className="flex items-center gap-2">
            <span className="font-mono-num text-xs text-white/60">{messages.length} events</span>
            <button
              type="button"
              onClick={() => setRcExpanded((v) => !v)}
              className="rounded-full p-1 text-white/60 hover:bg-white/10 hover:text-white"
              aria-label="Toggle FIA race control"
            >
              {rcExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
            </button>
          </div>
        </div>

        {rcExpanded && (
          <div className="max-h-[240px] space-y-2 overflow-y-auto p-3.5">
            {messages.length === 0 ? (
              <p className="py-4 text-center text-xs text-white/45">No FIA messages in current session.</p>
            ) : (
              messages.slice(0, 15).map((item, idx) => (
                <div
                  key={`${item.utc}-${idx}`}
                  className={`rounded-xl border border-white/10 border-l-4 px-3.5 py-2.5 text-xs ${flagColor(
                    item.flag,
                    item.category,
                  )}`}
                >
                  <div className="flex items-center justify-between text-[10px] font-bold uppercase tracking-wider opacity-85">
                    <span>{item.flag || item.category || 'CONTROL'}</span>
                    <span className="font-mono-num">{item.utc?.slice(11, 19) || ''}</span>
                  </div>
                  <p className="mt-1 text-white/95 leading-snug">{item.message}</p>
                </div>
              ))
            )}
          </div>
        )}
      </div>

      {/* Collapsible Team Radio & Audio Transcriptions */}
      <div className="liquid-surface rounded-3xl overflow-hidden">
        <div className="flex items-center justify-between border-b border-white/10 px-5 py-3">
          <div className="flex items-center gap-2">
            <Volume2 className="h-4 w-4 text-sky-300" />
            <h3 className="font-display text-sm font-bold text-white">Team radio and transcriptions</h3>
          </div>
          <div className="flex items-center gap-2">
            {radio.length > 0 && (
              <button
                type="button"
                onClick={toggleRate}
                className="rim-chip rounded-full px-2 py-0.5 font-mono-num text-[11px] font-semibold text-white/80 hover:text-white"
              >
                {playbackRate}x
              </button>
            )}
            <span className="font-mono-num text-xs text-white/60">{radio.length} clips</span>
            <button
              type="button"
              onClick={() => setRadioExpanded((v) => !v)}
              className="rounded-full p-1 text-white/60 hover:bg-white/10 hover:text-white"
              aria-label="Toggle team radio"
            >
              {radioExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
            </button>
          </div>
        </div>

        {radioExpanded && (
          <div className="max-h-[340px] space-y-2.5 overflow-y-auto p-3.5">
            {radio.length === 0 ? (
              <p className="py-4 text-center text-xs text-white/45">Waiting for pit-wall radio transmissions...</p>
            ) : (
              radio.slice(0, 10).map((r) => {
                const key = radioKey(r);
                const rawCol = r.team_colour || '38BDF8';
                const col = rawCol.startsWith('#') ? rawCol : `#${rawCol}`;
                const resolvedText = transcripts[key] ?? r.transcript ?? '';
                const isPlaying = playingKey === key;
                const isListening = listeningKey === key;
                const isTranscribing = transcribingKey === key;
                const isEditing = editingKey === key;

                return (
                  <div
                    key={key}
                    className="rounded-2xl border border-white/10 bg-white/[0.04] p-3 text-xs space-y-2"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5 min-w-0">
                        <DriverAvatar
                          src={r.headshot_url}
                          name={r.full_name}
                          tla={r.tla || r.racing_number}
                          teamColour={col}
                          size="xs"
                        />
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <span className="font-mono-num font-bold text-white">
                              {r.tla || `#${r.racing_number}`}
                            </span>
                            <span className="text-white/50">#{r.racing_number}</span>
                            <span className="font-mono-num text-[10px] text-white/45">
                              {r.utc?.slice(11, 19) || ''}
                            </span>
                          </div>
                          {r.team_name && r.team_name !== '--' && (
                            <div className="text-[11px] text-white/50 truncate">{r.team_name}</div>
                          )}
                        </div>
                      </div>

                      <div className="flex items-center gap-1.5">
                        {r.audio_url && (
                          <>
                            <button
                              type="button"
                              onClick={() => togglePlay(key)}
                              className="rim-chip flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-white/[0.1]"
                            >
                              {isPlaying ? <Pause className="h-3 w-3" /> : <Play className="h-3 w-3" />}
                              <span>{isPlaying ? 'Pause' : 'Play'}</span>
                            </button>
                            <audio
                              ref={(el) => {
                                audioRefs.current[key] = el;
                              }}
                              preload="none"
                              src={r.audio_url}
                              onEnded={() => setPlayingKey(null)}
                              onPause={() => {
                                if (playingKey === key) setPlayingKey(null);
                              }}
                              className="hidden"
                            />
                          </>
                        )}

                        <button
                          type="button"
                          disabled={isTranscribing}
                          onClick={() => handleTranscribe(r)}
                          className="rim-chip flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-semibold text-sky-200 hover:bg-sky-500/20 disabled:opacity-50"
                        >
                          <FileText className="h-3 w-3" />
                          <span>{isTranscribing ? 'Reading...' : 'Transcribe'}</span>
                        </button>

                        <button
                          type="button"
                          onClick={() => startLiveCaption(r)}
                          className={`rim-chip flex items-center gap-1 rounded-full px-2 py-1 text-[11px] font-semibold ${
                            isListening
                              ? 'bg-red-500/25 text-red-200 border-red-400/50 animate-pulse'
                              : 'text-white/75 hover:text-white'
                          }`}
                          title="Live browser speech caption"
                        >
                          <Mic className="h-3 w-3" />
                          <span>{isListening ? 'Listening' : 'Caption'}</span>
                        </button>
                      </div>
                    </div>

                    {isEditing ? (
                      <div className="flex items-center gap-2">
                        <input
                          type="text"
                          value={draftText}
                          onChange={(e) => setDraftText(e.target.value)}
                          placeholder="Type radio transcript note..."
                          className="flex-1 rounded-xl border border-white/15 bg-black/40 px-3 py-1.5 text-xs text-white focus:outline-none focus:border-sky-400"
                        />
                        <button
                          type="button"
                          onClick={() => {
                            if (draftText.trim()) saveTranscript(key, draftText.trim());
                            setEditingKey(null);
                          }}
                          className="rounded-xl bg-sky-500/80 px-2.5 py-1.5 text-[11px] font-semibold text-white"
                        >
                          Save
                        </button>
                      </div>
                    ) : resolvedText ? (
                      <div className="flex items-start justify-between gap-2 rounded-xl border border-white/10 bg-black/25 px-3 py-2">
                        <p className="text-[12px] italic leading-relaxed text-white/90">
                          "{resolvedText}"
                        </p>
                        <div className="flex items-center gap-1 shrink-0">
                          <button
                            type="button"
                            onClick={() => {
                              setEditingKey(key);
                              setDraftText(resolvedText);
                            }}
                            className="rounded p-1 text-white/45 hover:text-white text-[10px]"
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            onClick={() => copyTranscript(key, resolvedText)}
                            className="rounded p-1 text-white/45 hover:text-white"
                            aria-label="Copy transcript"
                          >
                            {copiedKey === key ? (
                              <Check className="h-3 w-3 text-emerald-300" />
                            ) : (
                              <Copy className="h-3 w-3" />
                            )}
                          </button>
                        </div>
                      </div>
                    ) : statusNotes[key] ? (
                      <div className="flex items-center justify-between gap-2 rounded-xl border border-amber-400/20 bg-amber-500/10 px-3 py-1.5 text-[11px] text-amber-200/90">
                        <span>{statusNotes[key]}</span>
                        <button
                          type="button"
                          onClick={() => {
                            setEditingKey(key);
                            setDraftText('');
                          }}
                          className="shrink-0 font-semibold underline hover:text-white"
                        >
                          Add note
                        </button>
                      </div>
                    ) : null}
                  </div>
                );
              })
            )}
          </div>
        )}
      </div>
    </div>
  );
}

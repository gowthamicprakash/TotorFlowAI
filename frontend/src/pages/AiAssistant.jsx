import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Mic,
  Send,
  Sparkles,
  Volume2,
  Square,
  Settings2,
  Activity,
  Building2,
  Users,
  CalendarDays,
  Wallet,
  AudioLines,
  ShieldCheck,
  MessageSquare,
  Wrench,
  UserRound,
  UserMinus,
  ArrowRightLeft,
  Plus,
  RefreshCw,
  AlertCircle,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { useToast } from '../components/Toast';
import NoBranchState from '../components/NoBranchState';
import AiMessage from '../components/AiMessage';
import { Badge, Card, ErrorBanner, Select } from '../components/ui';
import api from '../services/api';
import { cn, formatCurrency, getErrorMessage } from '../utils/format';
import { getVoicePrefs, saveVoicePrefs } from '../utils/voicePrefs';

const RECENT_KEY_PREFIX = 'tutorflow_ai_recent';
const ACTIVE_CONVERSATION_PREFIX = 'tutorflow_active_conversation';

const recentKey = (user) => `${RECENT_KEY_PREFIX}_${user?.teacherId ?? 'guest'}`;
const conversationKey = (user) => `${ACTIVE_CONVERSATION_PREFIX}_${user?.teacherId ?? 'guest'}`;

const SUGGESTIONS = [
  'Add a student named Ananya',
  'Show my students',
  'List withdrawn students',
  'Show my branches',
  'How many students do I have?',
  'Create a branch named Indiranagar',
];

const STUDENT_INTENTS = new Set([
  'ADD_STUDENT',
  'WITHDRAW_STUDENT',
  'RESTORE_STUDENT',
  'TRANSFER_STUDENT',
  'TRANSFER_STUDENTS_BULK',
  'UPDATE_STUDENT',
]);

const BRANCH_INTENTS = new Set([
  'CREATE_BRANCH',
  'UPDATE_BRANCH_ADDRESS',
  'ARCHIVE_BRANCH',
  'RESTORE_BRANCH',
]);

const CONFIRMATION_LABELS = {
  ADD_STUDENT: 'add the student',
  WITHDRAW_STUDENT: 'withdraw the student',
  RESTORE_STUDENT: 'restore the student',
  TRANSFER_STUDENT: 'transfer the student',
  TRANSFER_STUDENTS_BULK: 'transfer the students',
  ARCHIVE_BRANCH: 'archive the branch',
  RESTORE_BRANCH: 'restore the branch',
};

const confirmationLabelFor = (intent) => CONFIRMATION_LABELS[intent] || 'confirm the action';

const recentFor = (metadata, message) => {
  const intent = metadata?.intent;
  const student = metadata?.student;
  const branch = metadata?.branch;
  switch (intent) {
    case 'ADD_STUDENT':
      return {
        label: 'Student added',
        detail: student ? `${student.fullName} · ${student.branchName || 'no batch'}` : 'Student record saved',
      };
    case 'WITHDRAW_STUDENT':
      return {
        label: 'Student withdrawn',
        detail: student ? `${student.fullName} · record kept` : 'Withdrawal saved',
      };
    case 'RESTORE_STUDENT':
      return {
        label: 'Student restored',
        detail: student ? `${student.fullName} · ${student.branchName || 'active'}` : 'Student restored',
      };
    case 'TRANSFER_STUDENT':
      return {
        label: 'Student transferred',
        detail: student ? `${student.fullName} · ${student.branchName || 'new branch'}` : 'Transfer recorded',
      };
    case 'TRANSFER_STUDENTS_BULK':
      return {
        label: 'Bulk transfer',
        detail: `${metadata.transferredCount ?? 0} students · ${metadata.fromBranch || 'source'} → ${metadata.toBranch || 'destination'}`,
      };
    case 'CREATE_BRANCH':
      return {
        label: 'Branch created',
        detail: branch ? `${branch.name} · ${branch.branchCode || 'code assigned'}` : 'Branch record saved',
      };
    case 'UPDATE_BRANCH_ADDRESS':
      return { label: 'Branch updated', detail: branch?.name || 'Branch details saved' };
    case 'ARCHIVE_BRANCH':
      return { label: 'Branch archived', detail: branch?.name || 'Branch archived' };
    case 'RESTORE_BRANCH':
      return { label: 'Branch restored', detail: branch?.name || 'Branch restored' };
    case 'UPDATE_STUDENT':
      return { label: 'Student updated', detail: student?.fullName || 'Profile saved' };
    default:
      return { label: 'Action completed', detail: message?.text?.slice(0, 90) || 'Saved by the assistant' };
  }
};

const timeNow = () =>
  new Date().toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' });

const formatMessageTime = (value) => {
  if (!value) return timeNow();
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return timeNow();
  return date.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' });
};

const formatConversationTime = (value) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const today = new Date();
  if (date.toDateString() === today.toDateString()) {
    return date.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' });
  }
  return date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
};

const newClientMessageId = () => {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `msg-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`;
};

const mapServerMessage = (raw) => {
  const metadata = raw.metadata || {};
  const outcome = metadata.outcome;
  const intent = metadata.intent || null;
  const role = raw.role === 'USER' ? 'user' : 'assistant';
  const base = {
    id: `server-${raw.id}`,
    role,
    text: raw.content,
    time: formatMessageTime(raw.createdAt),
    outcome,
    intent,
  };

  if (role === 'user') {
    return base;
  }

  const message = {
    ...base,
    meta: intent
      ? `Backend · ${String(intent).toLowerCase()}${outcome ? ` · ${String(outcome).toLowerCase()}` : ''}`
      : undefined,
  };

  if (outcome === 'FAILED') {
    message.kind = 'error';
    return message;
  }

  if (intent && STUDENT_INTENTS.has(intent) && metadata.student) {
    message.kind = 'student';
    message.data = metadata.student;
    message.action = intent;
    return message;
  }

  if (intent && BRANCH_INTENTS.has(intent) && metadata.branch && typeof metadata.branch === 'object') {
    message.kind = 'branch';
    message.data = metadata.branch;
    message.action = intent;
    return message;
  }

  if (intent === 'LIST_BRANCHES' && Array.isArray(metadata.branches) && metadata.branches.length > 0) {
    message.kind = 'branches';
    message.data = metadata.branches;
    return message;
  }

  if (intent === 'TRANSFER_STUDENTS_BULK' && typeof metadata.transferredCount === 'number') {
    message.kind = 'transferBulk';
    message.data = {
      transferredCount: metadata.transferredCount,
      fromBranch: metadata.fromBranch,
      toBranch: metadata.toBranch,
    };
    return message;
  }

  if (
    ['LIST_STUDENTS', 'FIND_STUDENT', 'LIST_WITHDRAWN_STUDENTS'].includes(intent) &&
    Array.isArray(metadata.students) &&
    metadata.students.length > 0
  ) {
    message.kind = 'students';
    message.data = metadata.students;
    return message;
  }

  if (Array.isArray(metadata.candidates) && metadata.candidates.length > 0) {
    message.kind = 'students';
    message.data = metadata.candidates;
  }

  return message;
};

const loadRecent = (key) => {
  try {
    const parsed = JSON.parse(localStorage.getItem(key) || '[]');
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
};

const toolList = [
  { label: 'Student registry', detail: 'Create with confirmation', icon: UserRound },
  { label: 'Student lifecycle', detail: 'Withdraw & restore', icon: UserMinus },
  { label: 'Branch transfers', detail: 'Move between branches', icon: ArrowRightLeft },
  { label: 'Branch management', detail: 'Create, archive, restore', icon: Building2 },
  { label: 'Conversation memory', detail: 'Saved history', icon: MessageSquare },
];

export default function AiAssistant() {
  const { user, selectedBranch, refreshBranches } = useApp();
  const toast = useToast();

  const [conversations, setConversations] = useState([]);
  const [activeConversationId, setActiveConversationId] = useState(null);
  const [messages, setMessages] = useState([]);
  const [loadingConversation, setLoadingConversation] = useState(true);
  const [chatStatus, setChatStatus] = useState(null);
  const [pendingRetry, setPendingRetry] = useState(null);

  const [input, setInput] = useState('');
  const [inputSource, setInputSource] = useState('text');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const [listening, setListening] = useState(false);
  const [speaking, setSpeaking] = useState(false);
  const [voicePrefs, setVoicePrefs] = useState(() => getVoicePrefs());
  const [recent, setRecent] = useState(() => loadRecent(recentKey(user)));
  const [stats, setStats] = useState(null);
  const [refData, setRefData] = useState({ students: [], batches: [] });

  const recognitionRef = useRef(null);
  const feedRef = useRef(null);
  const sendLockRef = useRef(false);

  const firstName = user?.fullName?.split(' ')[0] || 'there';
  const academy = user?.businessName || selectedBranch?.name || 'your academy';
  const speechSupported =
    typeof window !== 'undefined' &&
    Boolean(window.SpeechRecognition || window.webkitSpeechRecognition);

  const welcomeText = `Hi ${firstName}! I'm your TutorFlow assistant for ${academy}. I can add, find, withdraw, restore and transfer students, plus create or archive branches. Every write is confirmed with you before it is saved.`;

  const lastAssistant = [...messages].reverse().find((message) => message.role === 'assistant');
  const awaitingConfirmation = lastAssistant?.outcome === 'CONFIRMATION';

  const providerLabel = chatStatus
    ? chatStatus.provider === 'openai'
      ? chatStatus.model || 'AI provider'
      : 'Rules engine'
    : 'Assistant';
  const providerReady = chatStatus ? chatStatus.available : true;

  const speak = useCallback(
    (text) => {
      if (!voicePrefs.enabled || !text || typeof window === 'undefined' || !window.speechSynthesis) {
        return;
      }
      window.speechSynthesis.cancel();
      const utterance = new SpeechSynthesisUtterance(text);
      utterance.lang = 'en-IN';
      utterance.rate = voicePrefs.rate;
      utterance.onstart = () => setSpeaking(true);
      utterance.onend = () => setSpeaking(false);
      utterance.onerror = () => setSpeaking(false);
      window.speechSynthesis.speak(utterance);
    },
    [voicePrefs.enabled, voicePrefs.rate]
  );

  const stopSpeaking = useCallback(() => {
    if (typeof window !== 'undefined' && window.speechSynthesis) {
      window.speechSynthesis.cancel();
    }
    setSpeaking(false);
  }, []);

  const addRecent = useCallback(
    (label, detail, status = 'Executed') => {
      const entry = { id: `${Date.now()}-${Math.random()}`, label, detail, time: timeNow(), status };
      setRecent((current) => {
        const next = [entry, ...current].slice(0, 8);
        localStorage.setItem(recentKey(user), JSON.stringify(next));
        return next;
      });
    },
    [user]
  );

  const refreshRefData = useCallback(async () => {
    if (!selectedBranch) return { students: [], batches: [] };
    const [studentsRes, batchesRes] = await Promise.all([
      api.get(`/students?branchId=${selectedBranch.id}`),
      api.get(`/batches?branchId=${selectedBranch.id}`),
    ]);
    const data = { students: studentsRes.data || [], batches: batchesRes.data || [] };
    setRefData(data);
    return data;
  }, [selectedBranch]);

  const refreshStats = useCallback(async () => {
    if (!selectedBranch) return null;
    try {
      const res = await api.get(`/overview/branch/${selectedBranch.id}`);
      setStats(res.data);
      return res.data;
    } catch {
      return null;
    }
  }, [selectedBranch]);

  const refreshConversations = useCallback(async () => {
    try {
      const res = await api.get('/chat/conversations');
      const list = res.data || [];
      setConversations(list);
      return list;
    } catch {
      return [];
    }
  }, []);

  useEffect(() => {
    let active = true;
    const load = async () => {
      setLoadingConversation(true);
      setError('');
      try {
        const listRes = await api.get('/chat/conversations');
        if (!active) return;
        const list = listRes.data || [];
        setConversations(list);

        const storedId = Number(localStorage.getItem(conversationKey(user)));
        const chosen = list.find((conversation) => conversation.id === storedId) || list[0] || null;

        if (chosen) {
          setActiveConversationId(chosen.id);
          localStorage.setItem(conversationKey(user), String(chosen.id));
          const messagesRes = await api.get(`/chat/conversations/${chosen.id}/messages`);
          if (active) setMessages((messagesRes.data || []).map(mapServerMessage));
        } else {
          setActiveConversationId(null);
          setMessages([]);
        }
      } catch (err) {
        if (active) setError(getErrorMessage(err));
      } finally {
        if (active) setLoadingConversation(false);
      }
    };
    load();

    api
      .get('/chat/status')
      .then((res) => {
        if (active) setChatStatus(res.data);
      })
      .catch(() => {});

    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.teacherId]);

  useEffect(() => {
    if (!selectedBranch) return;
    refreshRefData().catch(() => {});
    refreshStats();
  }, [selectedBranch?.id, refreshRefData, refreshStats]);

  useEffect(() => {
    const feed = feedRef.current;
    if (feed) feed.scrollTop = feed.scrollHeight;
  }, [messages, busy, loadingConversation]);

  useEffect(
    () => () => {
      if (typeof window !== 'undefined' && window.speechSynthesis) {
        window.speechSynthesis.cancel();
      }
      recognitionRef.current?.abort?.();
    },
    []
  );

  const updateVoicePrefs = (patch) => {
    const next = { ...voicePrefs, ...patch };
    setVoicePrefs(next);
    saveVoicePrefs(next);
    if (patch.enabled === false) stopSpeaking();
  };

  const selectConversation = async (conversation) => {
    if (busy || conversation.id === activeConversationId) return;
    stopSpeaking();
    setPendingRetry(null);
    setMessages([]);
    setActiveConversationId(conversation.id);
    localStorage.setItem(conversationKey(user), String(conversation.id));
    setLoadingConversation(true);
    setError('');
    try {
      const res = await api.get(`/chat/conversations/${conversation.id}/messages`);
      setMessages((res.data || []).map(mapServerMessage));
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoadingConversation(false);
    }
  };

  const startNewConversation = async () => {
    if (busy) return;
    stopSpeaking();
    stopListening();
    setBusy(true);
    setError('');
    setPendingRetry(null);
    try {
      const res = await api.post('/chat/conversations', {});
      setActiveConversationId(res.data.id);
      localStorage.setItem(conversationKey(user), String(res.data.id));
      setMessages([]);
      setConversations((current) => [res.data, ...current]);
    } catch (err) {
      setError(getErrorMessage(err));
      toast.error('Could not start a new conversation.');
    } finally {
      setBusy(false);
    }
  };

  const send = async (raw, forcedClientId, forcedSource) => {
    const text = (raw ?? input).trim();
    if (!text || busy || sendLockRef.current) return;

    sendLockRef.current = true;
    setBusy(true);
    setError('');
    if (pendingRetry) {
      setMessages((current) =>
        current.filter((message) => message.id !== `temp-${pendingRetry.clientMessageId}`)
      );
    }
    setPendingRetry(null);
    setInput('');
    const source = forcedSource || inputSource;
    setInputSource('text');
    stopSpeaking();

    const clientMessageId = forcedClientId || newClientMessageId();
    const tempId = `temp-${clientMessageId}`;
    setMessages((current) => [
      ...current,
      { id: tempId, role: 'user', text, time: timeNow(), source },
    ]);

    try {
      let conversationId = activeConversationId;
      if (!conversationId) {
        const created = await api.post('/chat/conversations', {});
        conversationId = created.data.id;
        setActiveConversationId(conversationId);
        localStorage.setItem(conversationKey(user), String(conversationId));
      }

      const res = await api.post(`/chat/conversations/${conversationId}/messages`, {
        content: text,
        clientMessageId,
      });

      const userMessage = { ...mapServerMessage(res.data.userMessage), source };
      const assistantMessage = mapServerMessage(res.data.assistantMessage);
      setMessages((current) => [
        ...current.filter((message) => message.id !== tempId),
        userMessage,
        assistantMessage,
      ]);
      speak(assistantMessage.text);

      if (res.data.outcome === 'COMPLETED') {
        const metadata = res.data.assistantMessage?.metadata || {};
        const entry = recentFor(metadata, assistantMessage);
        addRecent(entry.label, entry.detail);

        if (STUDENT_INTENTS.has(metadata.intent)) {
          refreshRefData().catch(() => {});
          refreshStats();
        }
        if (BRANCH_INTENTS.has(metadata.intent)) {
          refreshBranches().catch(() => {});
          refreshRefData().catch(() => {});
        }
      }
      if (res.data.outcome === 'FAILED') {
        addRecent('Action failed', assistantMessage.text.slice(0, 90), 'Failed');
      }

      refreshConversations();
    } catch (err) {
      setPendingRetry({ text, source, clientMessageId });
      setError(getErrorMessage(err));
      toast.error('The message was not sent. Nothing was saved.');
    } finally {
      sendLockRef.current = false;
      setBusy(false);
    }
  };

  const retryLast = () => {
    const retry = pendingRetry;
    if (!retry || busy) return;
    setMessages((current) => current.filter((message) => message.id !== `temp-${retry.clientMessageId}`));
    setPendingRetry(null);
    setError('');
    send(retry.text, retry.clientMessageId, retry.source);
  };

  const startListening = () => {
    if (busy) {
      toast.info('Give me a moment to finish the current action.');
      return;
    }
    if (!speechSupported) {
      toast.error('Voice input is not supported in this browser. Try Chrome or Edge.');
      return;
    }
    stopSpeaking();

    const Recognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    const recognition = new Recognition();
    recognition.lang = 'en-IN';
    recognition.interimResults = true;
    recognition.continuous = false;
    recognition.maxAlternatives = 1;

    let finalText = '';

    recognition.onstart = () => setListening(true);
    recognition.onresult = (event) => {
      let interim = '';
      for (let index = event.resultIndex; index < event.results.length; index += 1) {
        const transcript = event.results[index][0].transcript;
        if (event.results[index].isFinal) finalText += transcript;
        else interim += transcript;
      }
      if (interim || finalText) {
        setInput(interim || finalText);
        setInputSource('voice');
      }
    };
    recognition.onerror = (event) => {
      setListening(false);
      if (event.error === 'not-allowed') toast.error('Microphone permission was denied.');
      else if (event.error !== 'aborted') toast.error(`Voice input error: ${event.error}`);
    };
    recognition.onend = () => {
      setListening(false);
      const transcript = finalText.trim();
      if (transcript) {
        setInput(transcript);
        setInputSource('voice');
        toast.info('Transcript ready. Review it, then press send.');
      }
    };

    recognitionRef.current = recognition;
    recognition.start();
  };

  const stopListening = () => {
    recognitionRef.current?.stop();
    setListening(false);
  };

  const clearRecent = () => {
    setRecent([]);
    localStorage.removeItem(recentKey(user));
    toast.success('Recent activity cleared.');
  };

  if (!selectedBranch) return <NoBranchState />;

  const waveformActive = listening || speaking;
  const activeConversation = conversations.find(
    (conversation) => conversation.id === activeConversationId
  );

  return (
    <div className="mx-auto max-w-[1400px] space-y-4">
      <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_320px]">
        <div className="space-y-5">
          <Card className="overflow-hidden p-0">
            <div className="flex flex-wrap items-center gap-2 border-b border-slate-100 px-4 py-2.5">
              <span
                className={cn(
                  'inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[10px] font-bold',
                  listening
                    ? 'bg-rose-50 text-rose-600'
                    : speaking
                      ? 'bg-indigo-50 text-indigo-600'
                      : 'bg-emerald-50 text-emerald-700'
                )}
              >
                <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-current" />
                {listening ? 'Listening…' : speaking ? 'Speaking…' : 'Voice ready'}
              </span>
              <span
                className={cn(
                  'inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-[10px] font-semibold',
                  providerReady
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                    : 'border-amber-200 bg-amber-50 text-amber-700'
                )}
                title={chatStatus?.message || 'Assistant provider status'}
              >
                <span
                  className={cn(
                    'h-1.5 w-1.5 rounded-full',
                    providerReady ? 'bg-emerald-500' : 'bg-amber-500'
                  )}
                />
                {providerReady ? providerLabel : `${providerLabel} unavailable`}
              </span>
              <span className="rounded-full border border-slate-200 bg-slate-50 px-2.5 py-1 text-[10px] font-semibold text-slate-500">
                English (India)
              </span>
              {busy && (
                <span className="flex items-center gap-1 rounded-full bg-amber-50 px-2.5 py-1 text-[10px] font-bold text-amber-600">
                  <Activity className="h-3 w-3 animate-pulse" />
                  Processing
                </span>
              )}
              <div className="ml-auto flex items-center gap-2">
                {speaking && (
                  <button
                    type="button"
                    onClick={stopSpeaking}
                    className="flex items-center gap-1 rounded-full border border-rose-200 bg-rose-50 px-2.5 py-1 text-[10px] font-bold text-rose-600 hover:bg-rose-100"
                  >
                    <Square className="h-2.5 w-2.5" />
                    Stop playback
                  </button>
                )}
                <span className="hidden items-center gap-1 text-[10px] font-semibold text-slate-400 sm:flex">
                  <AudioLines className="h-3 w-3" />
                  {voicePrefs.enabled ? 'Output active' : 'Output muted'}
                </span>
              </div>
            </div>

            <div className="bg-gradient-to-br from-indigo-50/80 via-white to-emerald-50/70 px-4 py-7">
              <div className="mx-auto flex max-w-2xl flex-col items-center">
                <div
                  className={cn(
                    'flex h-16 w-16 items-center justify-center rounded-full bg-gradient-to-br from-indigo-500 to-purple-600 text-white shadow-lg shadow-indigo-200 transition-transform',
                    listening && 'recording-pulse scale-105'
                  )}
                >
                  {listening ? (
                    <Mic className="h-7 w-7" />
                  ) : speaking ? (
                    <Volume2 className="h-7 w-7" />
                  ) : (
                    <Sparkles className="h-7 w-7" />
                  )}
                </div>

                <div className="mt-4 flex h-10 items-end justify-center gap-1">
                  {[0, 1, 2, 3, 4, 5, 6].map((index) => (
                    <span
                      key={index}
                      className={cn(
                        'w-1.5 rounded-full bg-indigo-500 transition-all',
                        waveformActive ? 'wave-bar h-8' : 'h-2 bg-indigo-200'
                      )}
                      style={waveformActive ? { animationDelay: `${index * 0.09}s` } : undefined}
                    />
                  ))}
                </div>

                <p className="mt-3 text-center text-sm font-bold tracking-tight text-slate-900">
                  {listening
                    ? `Listening… ${input ? `“${input}”` : 'speak now'}`
                    : speaking
                      ? 'Speaking the response…'
                      : 'Ask or command your student operations'}
                </p>
                <p className="mt-1 text-center text-[11px] text-slate-500">
                  {selectedBranch.name} · writes are confirmed with you and saved on the backend
                </p>

                <form
                  onSubmit={(event) => {
                    event.preventDefault();
                    send();
                  }}
                  className="mt-5 flex w-full items-center gap-2"
                >
                  <div className="relative flex-1">
                    <input
                      value={input}
                      onChange={(event) => {
                        setInput(event.target.value);
                        if (inputSource !== 'text') setInputSource('text');
                      }}
                      placeholder="Try “Show my students”"
                      className="w-full rounded-xl border border-slate-200 bg-white py-3 pl-4 pr-12 text-xs font-medium text-slate-800 shadow-sm placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                    />
                    <button
                      type="button"
                      onClick={listening ? stopListening : startListening}
                      title={listening ? 'Stop listening' : 'Speak'}
                      aria-label={listening ? 'Stop listening' : 'Speak command'}
                      className={cn(
                        'absolute right-1.5 top-1.5 rounded-lg p-2 transition-colors',
                        listening
                          ? 'bg-rose-600 text-white hover:bg-rose-700'
                          : 'text-slate-400 hover:bg-indigo-50 hover:text-indigo-600'
                      )}
                    >
                      <Mic className="h-4 w-4" />
                    </button>
                  </div>
                  <button
                    type="submit"
                    disabled={!input.trim() || busy}
                    className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-indigo-600 text-white shadow-sm shadow-indigo-200 transition-all hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-300"
                    title="Send"
                    aria-label="Send message"
                  >
                    <Send className="h-4 w-4" />
                  </button>
                </form>

                {inputSource === 'voice' && input && (
                  <p className="mt-2 flex items-center gap-1 text-center text-[10px] font-semibold text-indigo-600">
                    <Mic className="h-3 w-3" />
                    Voice transcript — edit it above before sending.
                  </p>
                )}

                {awaitingConfirmation && (
                  <div className="mt-3 flex flex-wrap items-center justify-center gap-1.5 rounded-xl border border-amber-200 bg-amber-50/70 px-3 py-2">
                    <span className="text-[10px] font-bold uppercase tracking-wider text-amber-700">
                      Confirm action
                    </span>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => send(`Yes, ${confirmationLabelFor(lastAssistant?.intent)}`)}
                      className="rounded-full bg-emerald-600 px-3 py-1 text-[10px] font-bold text-white hover:bg-emerald-700 disabled:opacity-60"
                    >
                      Yes, {confirmationLabelFor(lastAssistant?.intent)}
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => send('No, cancel')}
                      className="rounded-full border border-slate-300 bg-white px-3 py-1 text-[10px] font-bold text-slate-600 hover:bg-slate-50 disabled:opacity-60"
                    >
                      No, cancel
                    </button>
                  </div>
                )}

                {pendingRetry && (
                  <div className="mt-3 flex w-full flex-wrap items-center justify-between gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2">
                    <span className="flex items-center gap-1.5 text-[10px] font-semibold text-rose-700">
                      <AlertCircle className="h-3 w-3" />
                      Last message was not sent. Nothing was saved.
                    </span>
                    <button
                      type="button"
                      onClick={retryLast}
                      disabled={busy}
                      className="flex items-center gap-1 rounded-full bg-rose-600 px-2.5 py-1 text-[10px] font-bold text-white hover:bg-rose-700 disabled:opacity-60"
                    >
                      <RefreshCw className="h-2.5 w-2.5" />
                      Retry
                    </button>
                  </div>
                )}

                {!speechSupported && (
                  <p className="mt-2 text-center text-[10px] font-semibold text-amber-600">
                    Voice input needs Chrome or Edge. Text commands work everywhere.
                  </p>
                )}

                <div className="mt-3 flex flex-wrap items-center justify-center gap-1.5">
                  {SUGGESTIONS.map((suggestion) => (
                    <button
                      key={suggestion}
                      type="button"
                      disabled={busy}
                      onClick={() => send(suggestion)}
                      className="rounded-full border border-slate-200 bg-white px-3 py-1 text-[10px] font-semibold text-slate-600 shadow-2xs transition-colors hover:border-indigo-300 hover:bg-indigo-50 hover:text-indigo-700 disabled:opacity-60"
                    >
                      {suggestion}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </Card>

          <Card className="p-0">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
              <div className="flex items-center gap-2">
                <div className="rounded-lg bg-indigo-50 p-1.5 text-indigo-600">
                  <MessageSquare className="h-4 w-4" />
                </div>
                <div>
                  <h2 className="text-sm font-bold text-slate-900">Active conversation</h2>
                  <p className="text-[10px] text-slate-400">
                    {awaitingConfirmation
                      ? 'Waiting for your confirmation'
                      : lastAssistant?.outcome === 'CLARIFICATION'
                        ? 'Waiting for your answer to continue'
                        : activeConversation
                          ? `Saved conversation · ${formatConversationTime(activeConversation.updatedAt)}`
                          : 'Your first message starts a saved conversation'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={startNewConversation}
                disabled={busy}
                className="flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-[10px] font-bold text-slate-500 hover:bg-slate-50 hover:text-slate-700 disabled:opacity-60"
              >
                <Plus className="h-3 w-3" />
                New chat
              </button>
            </div>

            {error && (
              <div className="px-4 pt-3">
                <ErrorBanner message={error} onDismiss={() => setError('')} />
              </div>
            )}

            <div ref={feedRef} className="max-h-[620px] space-y-4 overflow-y-auto px-4 py-4">
              {loadingConversation ? (
                <div className="flex items-center justify-center gap-2 py-6 text-[10px] font-semibold text-slate-400">
                  <RefreshCw className="h-3 w-3 animate-spin" />
                  Loading conversation…
                </div>
              ) : messages.length === 0 ? (
                <AiMessage
                  message={{ id: 'welcome', role: 'assistant', text: welcomeText, time: timeNow() }}
                  userName={user?.fullName}
                />
              ) : (
                messages.map((message) => (
                  <AiMessage key={message.id} message={message} userName={user?.fullName} />
                ))
              )}

              {busy && (
                <div className="flex animate-fade-in gap-2.5">
                  <div className="mt-4 flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-indigo-600 text-white">
                    <Sparkles className="h-3.5 w-3.5" />
                  </div>
                  <div className="rounded-2xl rounded-tl-sm border border-slate-200 bg-white px-4 py-3">
                    <div className="flex items-center gap-1">
                      {[0, 1, 2].map((index) => (
                        <span
                          key={index}
                          className="h-1.5 w-1.5 animate-bounce rounded-full bg-indigo-400"
                          style={{ animationDelay: `${index * 0.12}s` }}
                        />
                      ))}
                      <span className="ml-2 text-[10px] font-semibold text-slate-400">
                        Assistant is processing…
                      </span>
                    </div>
                  </div>
                </div>
              )}
            </div>
          </Card>
        </div>

        <aside className="space-y-4">
          <Card className="p-4">
            <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
              <span className="flex items-center gap-1.5 text-xs font-bold text-slate-900">
                <Settings2 className="h-3.5 w-3.5 text-indigo-500" />
                Voice preferences
              </span>
              <span
                className={cn(
                  'h-2 w-2 rounded-full',
                  voicePrefs.enabled ? 'bg-emerald-500' : 'bg-slate-300'
                )}
              />
            </div>

            <div className="mt-3 space-y-3">
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-[11px] font-bold text-slate-800">Speak responses</p>
                  <p className="text-[10px] text-slate-400">Play replies as audio</p>
                </div>
                <button
                  type="button"
                  onClick={() => updateVoicePrefs({ enabled: !voicePrefs.enabled })}
                  className={cn(
                    'relative h-5 w-9 rounded-full transition-colors',
                    voicePrefs.enabled ? 'bg-indigo-600' : 'bg-slate-300'
                  )}
                  aria-pressed={voicePrefs.enabled}
                >
                  <span
                    className={cn(
                      'absolute top-0.5 h-4 w-4 rounded-full bg-white shadow transition-all',
                      voicePrefs.enabled ? 'left-[18px]' : 'left-0.5'
                    )}
                  />
                </button>
              </div>

              <Select
                value={String(voicePrefs.rate)}
                onChange={(event) => updateVoicePrefs({ rate: Number(event.target.value) })}
                className="py-2 text-[11px]"
              >
                <option value="0.8">Pace: Slower (0.8×)</option>
                <option value="1">Pace: Standard (1×)</option>
                <option value="1.2">Pace: Faster (1.2×)</option>
              </Select>

              <div className="flex items-center justify-between rounded-lg bg-slate-50 px-2.5 py-2">
                <span className="flex items-center gap-1.5 text-[10px] font-semibold text-slate-500">
                  <Mic className="h-3 w-3" />
                  {speechSupported ? 'Microphone ready' : 'Voice input unsupported'}
                </span>
                <button
                  type="button"
                  onClick={stopSpeaking}
                  className="text-[10px] font-bold text-indigo-600 hover:underline disabled:text-slate-300"
                  disabled={!speaking}
                >
                  Stop audio
                </button>
              </div>
            </div>
          </Card>

          <Card className="p-4">
            <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
              <span className="flex items-center gap-1.5 text-xs font-bold text-slate-900">
                <MessageSquare className="h-3.5 w-3.5 text-indigo-500" />
                Conversations
              </span>
              <button
                type="button"
                onClick={startNewConversation}
                disabled={busy}
                className="flex items-center gap-0.5 text-[10px] font-bold text-indigo-600 hover:underline disabled:opacity-60"
              >
                <Plus className="h-2.5 w-2.5" />
                New
              </button>
            </div>

            {conversations.length === 0 ? (
              <p className="py-4 text-center text-[10px] text-slate-400">
                Send a message to start your first saved conversation.
              </p>
            ) : (
              <div className="mt-2 space-y-1">
                {conversations.slice(0, 6).map((conversation) => {
                  const isActive = conversation.id === activeConversationId;
                  return (
                    <button
                      key={conversation.id}
                      type="button"
                      onClick={() => selectConversation(conversation)}
                      disabled={busy}
                      className={cn(
                        'flex w-full items-start justify-between gap-2 rounded-lg px-2 py-1.5 text-left transition-colors disabled:opacity-60',
                        isActive ? 'bg-indigo-50' : 'hover:bg-slate-50'
                      )}
                    >
                      <div className="min-w-0">
                        <p
                          className={cn(
                            'truncate text-[10.5px] font-bold',
                            isActive ? 'text-indigo-700' : 'text-slate-700'
                          )}
                        >
                          {conversation.title || 'New conversation'}
                        </p>
                        <p className="text-[9px] font-medium text-slate-400">
                          {formatConversationTime(conversation.updatedAt)}
                        </p>
                      </div>
                      {isActive && (
                        <span className="mt-1 h-1.5 w-1.5 shrink-0 rounded-full bg-indigo-500" />
                      )}
                    </button>
                  );
                })}
              </div>
            )}
          </Card>

          <Card className="p-4">
            <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
              <span className="flex items-center gap-1.5 text-xs font-bold text-slate-900">
                <Wrench className="h-3.5 w-3.5 text-indigo-500" />
                Connected tools
              </span>
              <Badge tone="emerald">All active</Badge>
            </div>

            <div className="mt-2 space-y-1">
              {toolList.map(({ label, detail, icon: Icon }) => (
                <div
                  key={label}
                  className="flex items-center justify-between rounded-lg px-2 py-1.5 hover:bg-slate-50"
                >
                  <div className="flex min-w-0 items-center gap-2">
                    <span className="rounded-md bg-indigo-50 p-1 text-indigo-600">
                      <Icon className="h-3 w-3" />
                    </span>
                    <div className="min-w-0">
                      <p className="truncate text-[10.5px] font-bold text-slate-700">{label}</p>
                      <p className="truncate text-[9px] text-slate-400">{detail}</p>
                    </div>
                  </div>
                  <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-emerald-500" />
                </div>
              ))}
            </div>
          </Card>

          <Card className="p-4">
            <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
              <span className="flex items-center gap-1.5 text-xs font-bold text-slate-900">
                <Activity className="h-3.5 w-3.5 text-indigo-500" />
                Recent activity
              </span>
              {recent.length > 0 && (
                <button
                  type="button"
                  onClick={clearRecent}
                  className="text-[10px] font-bold text-slate-400 hover:text-rose-600"
                >
                  Clear
                </button>
              )}
            </div>

            {recent.length === 0 ? (
              <p className="py-4 text-center text-[10px] text-slate-400">
                Actions you run through the assistant appear here.
              </p>
            ) : (
              <div className="mt-2 space-y-2">
                {recent.slice(0, 5).map((item) => (
                  <div key={item.id} className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="truncate text-[10.5px] font-bold text-slate-700">{item.label}</p>
                      <p className="truncate text-[9.5px] text-slate-400">{item.detail}</p>
                    </div>
                    <div className="shrink-0 text-right">
                      <p className="text-[9px] font-semibold text-slate-400">{item.time}</p>
                      <p
                        className={cn(
                          'text-[9px] font-bold',
                          item.status === 'Failed' ? 'text-rose-600' : 'text-emerald-600'
                        )}
                      >
                        {item.status}
                      </p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>

          <Card className="overflow-hidden p-0">
            <div className="bg-gradient-to-br from-indigo-600 to-purple-700 p-4 text-white">
              <span className="flex items-center gap-1 text-[9px] font-bold uppercase tracking-wider text-indigo-200">
                <Building2 className="h-3 w-3" />
                Active branch
              </span>
              <p className="mt-1 text-sm font-extrabold tracking-tight">{selectedBranch.name}</p>
              <p className="mt-0.5 text-[10px] text-indigo-100">
                {selectedBranch.address || 'Address not set'}
              </p>
            </div>
            <div className="grid grid-cols-3 divide-x divide-slate-100 text-center">
              <div className="px-2 py-2.5">
                <Users className="mx-auto h-3 w-3 text-slate-400" />
                <p className="mt-0.5 text-xs font-black text-slate-900">{stats?.totalStudents ?? '—'}</p>
                <p className="text-[8.5px] font-bold uppercase tracking-wider text-slate-400">Students</p>
              </div>
              <div className="px-2 py-2.5">
                <CalendarDays className="mx-auto h-3 w-3 text-slate-400" />
                <p className="mt-0.5 text-xs font-black text-slate-900">{stats?.todayClasses ?? '—'}</p>
                <p className="text-[8.5px] font-bold uppercase tracking-wider text-slate-400">Today</p>
              </div>
              <div className="px-2 py-2.5">
                <Wallet className="mx-auto h-3 w-3 text-slate-400" />
                <p className="mt-0.5 truncate text-xs font-black text-rose-600">
                  {stats ? formatCurrency(stats.pendingFees) : '—'}
                </p>
                <p className="text-[8.5px] font-bold uppercase tracking-wider text-slate-400">Pending</p>
              </div>
            </div>
            <Link
              to="/overview"
              className="flex items-center justify-center gap-1 border-t border-slate-100 bg-slate-50 py-2 text-[10px] font-bold text-indigo-600 hover:bg-slate-100"
            >
              Open branch dashboard
            </Link>
          </Card>

          <div className="flex items-start gap-1.5 rounded-xl border border-emerald-100 bg-emerald-50/60 px-3 py-2 text-[9.5px] font-medium leading-relaxed text-emerald-700">
            <ShieldCheck className="mt-0.5 h-3 w-3 shrink-0" />
            Assistant actions use your authenticated session and workspace. The backend confirms every
            write before it appears on the dashboard.
          </div>

          <p className="text-center text-[9px] text-slate-400">
            {refData.students.length} students · {refData.batches.length} batches in context
          </p>
        </aside>
      </div>
    </div>
  );
}

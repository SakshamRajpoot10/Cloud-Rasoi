import React, { useState, useEffect, useRef } from 'react';
import { Sparkles, X, Send, Mic, MicOff, Trash2, ThumbsUp, ThumbsDown, CheckCircle2, ShieldAlert, ExternalLink } from 'lucide-react';
import { api, formatINR } from '../../shared/api/client';

const QUICK_PROMPTS = [
  'Hello',
  'What do you have?',
  '₹300 mein do veg dosa, delivery included',
  'दो मसाला डोसा, कुल तीन सौ रुपये के अंदर',
  'Is Coriander Mint Pesto peanut-free?',
  'Mera order kahan hai?',
];

export default function AssistantDrawer({ isOpen, onClose, currentUser, onRequireAuth, onApplyProposal }) {
  const [messages, setMessages] = useState([
    {
      id: 'welcome',
      role: 'assistant',
      text: 'Namaste! Welcome to Cloud Rasoi. Ask me in English, Hindi, or Hinglish — say "Hello", "What do you have?", find vegetarian meals under a delivered budget, check verified ingredients, or track your order.',
      cards: [],
      citations: [],
    },
  ]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const [threadId, setThreadId] = useState(() => 'th_' + Math.random().toString(36).slice(2, 10));
  const [status, setStatus] = useState(null);
  const [confirmingId, setConfirmingId] = useState(null);
  const [listening, setListening] = useState(false);
  const [micNote, setMicNote] = useState('');
  const inputRef = useRef(null);
  const endRef = useRef(null);
  const recognitionRef = useRef(null);

  useEffect(() => {
    if (isOpen) {
      api.assistantStatus().then(setStatus).catch(() => setStatus(null));
      setTimeout(() => inputRef.current?.focus(), 120);
    } else if (recognitionRef.current) {
      try { recognitionRef.current.stop(); } catch { /* ignore */ }
      setListening(false);
    }
  }, [isOpen]);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, loading]);

  useEffect(() => {
    if (!isOpen) return;
    const onKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [isOpen, onClose]);

  const sendMessage = async (textToSend) => {
    const clean = (textToSend ?? input).trim();
    if (!clean || loading) return;
    setInput('');
    setMicNote('');
    const userMsg = { id: 'u_' + Date.now(), role: 'user', text: clean };
    setMessages((prev) => [...prev, userMsg]);
    setLoading(true);
    try {
      const res = await api.assistantChat(clean, threadId);
      if (res.threadId) setThreadId(res.threadId);
      setMessages((prev) => [
        ...prev,
        {
          id: res.messageId || 'a_' + Date.now(),
          role: 'assistant',
          text: res.reply,
          intent: res.intent,
          cards: res.cards || [],
          citations: res.citations || [],
          proposal: res.proposal || null,
          mode: res.mode,
        },
      ]);
    } catch (err) {
      setMessages((prev) => [
        ...prev,
        {
          id: 'err_' + Date.now(),
          role: 'assistant',
          text: err.message || 'Assistant is unavailable right now. You can continue browsing kitchens and ordering normally.',
          isError: true,
        },
      ]);
    } finally {
      setLoading(false);
    }
  };

  const handleConfirmProposal = async (msgId, proposal) => {
    if (!currentUser) {
      onRequireAuth('Sign in to confirm and add this proposal to your cart.');
      return;
    }
    setConfirmingId(proposal.proposalId);
    try {
      const res = await api.confirmProposal(proposal.proposalId);
      onApplyProposal(res.payload);
      setMessages((prev) =>
        prev.map((m) =>
          m.id === msgId ? { ...m, proposal: { ...m.proposal, confirmed: true } } : m
        )
      );
    } catch (err) {
      setMessages((prev) => [
        ...prev,
        { id: 'p_err_' + Date.now(), role: 'assistant', text: err.message || 'Could not confirm proposal.', isError: true },
      ]);
    } finally {
      setConfirmingId(null);
    }
  };

  // Real Browser Voice Input (Web Speech API): transcribes into text box AND auto-sends!
  const handleMic = () => {
    if (listening && recognitionRef.current) {
      recognitionRef.current.stop();
      setListening(false);
      return;
    }
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      setMicNote('Your browser does not support built-in Speech Recognition. Please use Chrome/Edge or type your message.');
      return;
    }

    try {
      const recognition = new SpeechRecognition();
      recognitionRef.current = recognition;
      recognition.lang = 'en-IN';
      recognition.interimResults = true;
      recognition.continuous = false;
      recognition.maxAlternatives = 1;

      let finalTranscript = '';

      recognition.onstart = () => {
        setListening(true);
        setMicNote('Listening... speak now (will transcribe and send automatically).');
      };

      recognition.onresult = (event) => {
        let interim = '';
        for (let i = event.resultIndex; i < event.results.length; i++) {
          const t = event.results[i][0].transcript;
          if (event.results[i].isFinal) {
            finalTranscript += t;
          } else {
            interim += t;
          }
        }
        setInput((finalTranscript + interim).trim());
      };

      recognition.onerror = (event) => {
        setListening(false);
        if (event.error === 'not-allowed') {
          setMicNote('Microphone permission was denied. Please allow mic access in your browser address bar.');
        } else if (event.error === 'no-speech') {
          setMicNote('No speech detected. Tap the mic and try again.');
        } else {
          setMicNote(`Voice input error: ${event.error}. Please try again or type your message.`);
        }
      };

      recognition.onend = () => {
        setListening(false);
        const text = finalTranscript.trim();
        if (text) {
          setMicNote('');
          sendMessage(text);
        }
      };

      recognition.start();
    } catch {
      setListening(false);
      setMicNote('Could not start microphone. Please check browser mic permissions.');
    }
  };

  const handleFeedback = (messageId, rating) => {
    api.assistantFeedback({ threadId, messageId, rating }).catch(() => {});
  };

  const handleClear = () => {
    setMessages([
      {
        id: 'welcome_' + Date.now(),
        role: 'assistant',
        text: 'Conversation cleared. Say "Hello" or ask what dishes we have!',
        cards: [],
        citations: [],
      },
    ]);
    setThreadId('th_' + Math.random().toString(36).slice(2, 10));
  };

  if (!isOpen) return null;

  return (
    <div className="cr-assistant-backdrop" role="dialog" aria-modal="true" aria-label="Cloud Rasoi Food Assistant">
      <div className="cr-assistant-panel">
        <div className="cr-assistant-header">
          <div className="cr-assistant-title">
            <Sparkles size={18} />
            <div>
              <strong>Cloud Rasoi Assistant</strong>
              <span className="cr-badge-mode">
                {status?.mode === 'mock' || !status ? 'Grounded Local • Mock AI' : status.mode}
              </span>
            </div>
          </div>
          <div className="cr-assistant-actions">
            <button type="button" onClick={handleClear} className="cr-icon-btn" aria-label="Clear conversation" title="Clear chat">
              <Trash2 size={16} />
            </button>
            <button type="button" onClick={onClose} className="cr-icon-btn" aria-label="Close assistant">
              <X size={20} />
            </button>
          </div>
        </div>

        <div className="cr-assistant-prompts">
          {QUICK_PROMPTS.map((prompt) => (
            <button key={prompt} type="button" className="cr-prompt-chip" onClick={() => sendMessage(prompt)}>
              {prompt}
            </button>
          ))}
        </div>

        <div className="cr-assistant-messages" aria-live="polite">
          {messages.map((m) => (
            <div key={m.id} className={`cr-msg cr-msg-${m.role} ${m.isError ? 'cr-msg-error' : ''}`}>
              <p className="cr-msg-text">{m.text}</p>

              {m.cards?.length > 0 && (
                <div className="cr-msg-cards">
                  {m.cards.map((c, idx) => (
                    <div key={idx} className="cr-meal-card">
                      <div className="cr-meal-card-top">
                        <strong>{c.quantity} × {c.name}</strong>
                        <span className={c.isVeg ? 'cr-diet-veg' : 'cr-diet-nonveg'}>
                          {c.isVeg ? 'VEG' : 'NON-VEG'}
                        </span>
                      </div>
                      <div className="cr-meal-card-sub">{c.kitchenName} • {c.location}</div>
                      <div className="cr-meal-card-price">
                        <span>Subtotal {formatINR(c.subtotalPaise)} + Delivery {formatINR(c.deliveryFeePaise)} + Charges {formatINR(c.chargesPaise)}</span>
                        <strong>Total {formatINR(c.totalPaise)}</strong>
                      </div>
                    </div>
                  ))}
                </div>
              )}

              {m.proposal && (
                <div className="cr-proposal-box">
                  {m.proposal.confirmed ? (
                    <div className="cr-proposal-done">
                      <CheckCircle2 size={16} /> Added to cart! Open your cart to review & checkout.
                    </div>
                  ) : (
                    <>
                      <div className="cr-proposal-meta">
                        <ShieldAlert size={15} />
                        <span>Single-use proposal (expires in 2 min) • {formatINR(m.proposal.totalPaise)} delivered</span>
                      </div>
                      <button
                        type="button"
                        className="cr-btn-confirm-proposal"
                        disabled={confirmingId === m.proposal.proposalId}
                        onClick={() => handleConfirmProposal(m.id, m.proposal)}
                      >
                        {confirmingId === m.proposal.proposalId ? 'Confirming...' : `Confirm: Add ${m.proposal.quantity} × ${m.proposal.name} to Cart`}
                      </button>
                    </>
                  )}
                </div>
              )}

              {m.citations?.length > 0 && (
                <div className="cr-citations">
                  {m.citations.map((cit, i) => (
                    <span key={i} className="cr-citation-chip">
                      <ExternalLink size={11} /> {cit.title} (rev {cit.revision})
                    </span>
                  ))}
                </div>
              )}

              {m.role === 'assistant' && m.id !== 'welcome' && !m.isError && (
                <div className="cr-msg-feedback">
                  <button type="button" onClick={() => handleFeedback(m.id, 'up')} aria-label="Helpful"><ThumbsUp size={13} /></button>
                  <button type="button" onClick={() => handleFeedback(m.id, 'down')} aria-label="Not helpful"><ThumbsDown size={13} /></button>
                </div>
              )}
            </div>
          ))}
          {loading && <div className="cr-msg cr-msg-assistant cr-msg-loading">Checking live menu & demo charges...</div>}
          <div ref={endRef} />
        </div>

        {micNote && <div className="cr-mic-note">{micNote}</div>}

        <form
          className="cr-assistant-form"
          onSubmit={(e) => {
            e.preventDefault();
            sendMessage();
          }}
        >
          <button
            type="button"
            className={`cr-icon-btn ${listening ? 'cr-mic-active' : ''}`}
            onClick={handleMic}
            aria-label={listening ? 'Stop voice input' : 'Start voice input'}
            title={listening ? 'Listening... click to stop' : 'Speak to ask'}
            style={listening ? { background: '#c62828', color: '#fff', borderColor: '#c62828' } : undefined}
          >
            {listening ? <MicOff size={18} /> : <Mic size={18} />}
          </button>
          <input
            ref={inputRef}
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder={listening ? 'Listening...' : 'Ask in English, Hindi, or Hinglish...'}
            aria-label="Ask food assistant"
          />
          <button type="submit" className="cr-send-btn" disabled={loading || !input.trim()} aria-label="Send message">
            <Send size={17} />
          </button>
        </form>
      </div>
    </div>
  );
}

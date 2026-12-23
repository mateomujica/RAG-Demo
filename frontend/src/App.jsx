import { useEffect, useRef, useState } from "react";
import ReactMarkdown from "react-markdown";

const SUGGESTIONS = [
  "¿Qué productos tienen stock menor a 5?",
  "¿Cuál es el valor total del inventario de monitores?",
  "Necesito un mouse gamer",
  "¿Qué switches y qué colores tienen los teclados mecánicos?",
];

const SAMPLE_DOCS = [
  {
    docId: "ficha-perifericos",
    titulo: "Fichas Técnicas — Periféricos y Audio",
    path: "docs/ficha-perifericos.md",
  },
  {
    docId: "ficha-componentes",
    titulo: "Fichas Técnicas — Monitores y Componentes",
    path: "docs/ficha-componentes.md",
  },
];

const MODES = [
  { id: "AUTO", label: "Auto" },
  { id: "PRODUCTS", label: "Productos" },
  { id: "DOCUMENTS", label: "Documentos" },
  { id: "TEXT_TO_SQL", label: "SQL Libre" },
];

export default function App() {
  const [messages, setMessages] = useState([]);
  const [history, setHistory] = useState([]);
  const [activeId, setActiveId] = useState(null);
  const [mode, setMode] = useState("AUTO");
  const [input, setInput] = useState("");
  const [loading, setLoading] = useState(false);
  const [ingesting, setIngesting] = useState(false);
  const [ingestStatus, setIngestStatus] = useState("");

  const bottomRef = useRef(null);
  const inputRef = useRef(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages, loading]);

  async function handleLoadAllData() {
    setIngesting(true);
    setIngestStatus("Cargando 25 productos y fichas...");
    try {
      const seedRes = await fetch("/api/products/seed", { method: "POST" });
      if (!seedRes.ok) {
        throw new Error(`Error en seed de productos (HTTP ${seedRes.status})`);
      }
      const seedData = await seedRes.json();

      let totalChunks = 0;
      for (const doc of SAMPLE_DOCS) {
        const res = await fetch("/api/documents/ingest-file", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(doc),
        });
        if (!res.ok) {
          throw new Error(
            `Error al ingestar ${doc.docId} (HTTP ${res.status})`,
          );
        }
        const data = await res.json();
        totalChunks += data.chunksSaved;
      }

      setIngestStatus(
        `Listo: ${seedData.productsSeeded} productos + ${SAMPLE_DOCS.length} fichas (${totalChunks} chunks).`,
      );
    } catch (err) {
      setIngestStatus(`Error: ${err.message}`);
    } finally {
      setIngesting(false);
    }
  }

  async function sendQuestion(rawQuestion) {
    const question = rawQuestion.trim();
    if (!question || loading) return;

    const id = Date.now();
    setInput("");
    setLoading(true);
    setActiveId(id);

    setMessages((prev) => [...prev, { id, role: "user", text: question }]);

    try {
      const res = await fetch("/api/query", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ question, mode }),
      });

      if (!res.ok) {
        throw new Error(`El servidor respondió HTTP ${res.status}`);
      }

      const data = await res.json();

      setMessages((prev) => [
        ...prev,
        {
          id: `${id}-assistant`,
          role: "assistant",
          text: data.answer,
        },
      ]);

      const time = new Date().toLocaleTimeString("es-AR", {
        hour: "2-digit",
        minute: "2-digit",
      });
      setHistory((prev) => [{ id, question, time }, ...prev]);
    } catch (err) {
      setMessages((prev) => [
        ...prev,
        {
          id: `${id}-error`,
          role: "assistant",
          error: true,
          text: `Error al consultar el backend: ${err.message}`,
        },
      ]);
    } finally {
      setLoading(false);
      inputRef.current?.focus();
    }
  }

  function handleSubmit(e) {
    e.preventDefault();
    sendQuestion(input);
  }

  function handleKeyDown(e) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      sendQuestion(input);
    }
  }

  function jumpToQuery(id) {
    setActiveId(id);
    const el = document.getElementById(`msg-${id}`);
    el?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  return (
    <div className="layout">
      <aside className="sidebar">
        <div className="sidebar-header">
          <h1>RAG DEMO</h1>
        </div>

        <div className="sidebar-actions">
          <button
            className="btn-secondary"
            onClick={handleLoadAllData}
            disabled={ingesting}
          >
            {ingesting ? "Cargando..." : "Cargar catálogo (25 prod + fichas)"}
          </button>
          <div className="ingest-status">{ingestStatus}</div>
        </div>

        <div className="history-title">Consultas realizadas</div>
        <div className="history-list">
          {history.length === 0 ? (
            <div className="history-empty">
              Todavía no hiciste ninguna consulta.
            </div>
          ) : (
            history.map((item) => (
              <div
                key={item.id}
                className={`history-item ${item.id === activeId ? "active" : ""}`}
                onClick={() => jumpToQuery(item.id)}
              >
                <div className="history-item-text">{item.question}</div>
                <div className="history-item-meta">
                  <span>{item.time}</span>
                </div>
              </div>
            ))
          )}
        </div>
      </aside>

      <main className="main">
        <header className="chat-header">
          <div className="header-controls">
            <div
              className="mode-pills"
              role="group"
              aria-label="Modo de consulta"
            >
              {MODES.map((m) => (
                <button
                  key={m.id}
                  type="button"
                  className={`mode-pill ${mode === m.id ? "active" : ""}`}
                  onClick={() => setMode(m.id)}
                >
                  {m.label}
                </button>
              ))}
            </div>
          </div>
        </header>

        <section className="messages">
          {messages.length === 0 ? (
            <div className="empty-state">
              <h2>¿En qué te puedo ayudar?</h2>
              <p>
                Consultá por precios, stock, recomendaciones de productos o
                características técnicas.
              </p>
              <div className="suggestions">
                {SUGGESTIONS.map((s) => (
                  <button
                    key={s}
                    className="suggestion-btn"
                    onClick={() => sendQuestion(s)}
                  >
                    {s}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            messages.map((msg) => (
              <div
                key={msg.id}
                id={msg.role === "user" ? `msg-${msg.id}` : undefined}
                className={`msg ${msg.role}`}
              >
                <div className={`bubble ${msg.error ? "error" : ""}`}>
                  {msg.role === "assistant" && !msg.error ? (
                    <ReactMarkdown>{msg.text}</ReactMarkdown>
                  ) : (
                    msg.text
                  )}
                </div>
              </div>
            ))
          )}

          {loading && (
            <div className="msg assistant">
              <div className="bubble loading">Pensando...</div>
            </div>
          )}

          <div ref={bottomRef} />
        </section>

        <footer className="composer">
          <form className="composer-inner" onSubmit={handleSubmit}>
            <textarea
              ref={inputRef}
              rows={1}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={handleKeyDown}
              placeholder="Escribí tu pregunta... (Enter para enviar, Shift+Enter para nueva línea)"
              required
            />
            <button
              className="btn-send"
              type="submit"
              disabled={loading || !input.trim()}
            >
              Enviar
            </button>
          </form>
        </footer>
      </main>
    </div>
  );
}

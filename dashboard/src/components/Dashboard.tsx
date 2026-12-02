"use client";

import { type CSSProperties, Fragment, type PointerEvent as ReactPointerEvent, type ReactNode, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { apiLabel } from "@/lib/api-labels";
import { SCENARIOS, VULN_SCENARIOS, ScenarioAbort, judge, summarize, type Call, type Scenario, type ScenarioContext, type StepResult } from "@/lib/scenarios";
import type { CallGraph, InvokeResult, TraceReplay, TraceSummary } from "@/lib/types";
import styles from "./Dashboard.module.css";

interface LogLine {
  id: number;
  text: string;
  tone: "call" | "sql" | "err" | "info";
  ms?: number;
}

/** 화면 상태를 건드리지 않는 순수 조회. 상태 반영은 호출한 쪽에서 한다. */
async function getJson<T>(url: string): Promise<T> {
  const res = await fetch(url, { cache: "no-store" });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error((data as { error?: string }).error ?? `HTTP ${res.status}`);
  return data as T;
}

/** Tempo 루트 스팬 이름 "http post /api/orders" → "POST /api/orders" */
function requestLabel(rootName: string): string {
  const [method, ...rest] = rootName.replace(/^http /, "").split(" ");
  return `${method.toUpperCase()} ${rest.join(" ")}`;
}

/** 행의 API 설명. 예: "주문하기" */
function rowApiName(t: TraceSummary): string | null {
  const [method, ...rest] = requestLabel(t.rootName).split(" ");
  return apiLabel(method, rest.join(" "));
}

type TraceTab = "all" | "ok" | "rejected" | "error";

function traceTab(t: TraceSummary): Exclude<TraceTab, "all"> {
  if (t.category === "SYSTEM" || t.category === "CONCURRENCY") return "error";
  if (t.category === "CLIENT" || t.category === "BUSINESS") return "rejected";
  return "ok";
}

const TAB_LABEL: Record<TraceTab, string> = { all: "전체", ok: "정상", rejected: "거절", error: "오류" };

/** 상태 알약. 참조 디자인의 Paid / To pack / Packed 처럼 옅은 배경 + 진한 글자 */
function statusPill(t: TraceSummary): { cls: string; text: string } {
  switch (t.category) {
    case "SYSTEM":
      return { cls: styles.pillBad, text: "오류" };
    case "CONCURRENCY":
      return { cls: styles.pillWarn, text: "동시성" };
    case "CLIENT":
    case "BUSINESS":
      return { cls: styles.pillGray, text: "거절" };
    default:
      return { cls: styles.pillOk, text: "정상" };
  }
}

/**
 * 시나리오가 보낸 요청을 Tempo 에 잡히기 전에 바로 목록에 올리기 위한 임시 행.
 * 분류는 응답으로 추정하고, Tempo 검색 결과가 오면 그쪽 값으로 바뀐다.
 */
function localRow(req: Call, r: InvokeResult, startMs: number): TraceSummary | null {
  if (!r.traceId) return null;
  const code = r.status >= 400 ? ((r.body as { code?: string } | null)?.code ?? null) : null;
  const category: TraceSummary["category"] =
    r.status < 400 ? null : r.status >= 500 ? "SYSTEM" : code === "OPTIMISTIC_LOCK" ? "CONCURRENCY" : r.status === 409 ? "BUSINESS" : "CLIENT";
  return {
    traceId: r.traceId,
    rootName: `http ${req.method.toLowerCase()} ${req.path}`,
    startMs,
    durationMs: r.durationMs,
    error: category === "SYSTEM" || category === "CONCURRENCY",
    category,
    code,
  };
}

const SIDEBAR_DEFAULT = 268;
const SIDEBAR_MIN = 220;
const SIDEBAR_MAX = 520;
const SIDEBAR_KEY = "dashboard.sidebarWidth";
const CLEARED_KEY = "dashboard.clearedAt";
const clampSidebar = (w: number) => Math.round(Math.min(SIDEBAR_MAX, Math.max(SIDEBAR_MIN, w)));

/** 사생활 보호 모드 등에서는 저장소 접근이 막힐 수 있다. 그때는 저장 없이 동작한다 */
function readStorage(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}
function writeStorage(key: string, value: string) {
  try {
    localStorage.setItem(key, value);
  } catch {
    /* 저장 못 해도 화면은 그대로 동작한다 */
  }
}

const clock = (ms: number) =>
  new Date(ms).toLocaleTimeString("ko-KR", { hour12: false, hour: "2-digit", minute: "2-digit", second: "2-digit" });

const Icon = {
  logo: (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <circle cx="6" cy="6" r="2.5" /><circle cx="18" cy="6" r="2.5" /><circle cx="12" cy="18" r="2.5" />
      <path d="M8 7.5 10.8 16M16 7.5 13.2 16M8.5 6h7" />
    </svg>
  ),
  search: (
    <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
      <circle cx="11" cy="11" r="6.5" /><path d="m20 20-4.2-4.2" />
    </svg>
  ),
  pulse: (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 12h4l3-7 4 14 3-7h4" />
    </svg>
  ),
  check: (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
      <path d="m5 12.5 4.5 4.5L19 7.5" />
    </svg>
  ),
  ban: (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
      <circle cx="12" cy="12" r="8" /><path d="m6.5 6.5 11 11" />
    </svg>
  ),
  alert: (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M12 3.5 21.5 20h-19z" /><path d="M12 10v4.5M12 17.2v.3" />
    </svg>
  ),
  refresh: (
    <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7" />
    </svg>
  ),
  play: (
    <svg viewBox="0 0 24 24" width="14" height="14" fill="currentColor">
      <path d="M8 5.5v13a1 1 0 0 0 1.5.86l10.4-6.5a1 1 0 0 0 0-1.72L9.5 4.64A1 1 0 0 0 8 5.5z" />
    </svg>
  ),
  close: (
    <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
      <path d="M6 6l12 12M18 6 6 18" />
    </svg>
  ),
  copy: (
    <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <rect x="9" y="9" width="11" height="11" rx="2" /><path d="M5 15V6a2 2 0 0 1 2-2h9" />
    </svg>
  ),
};

const LOG_DOT: Record<LogLine["tone"], string> = {
  call: "var(--accent)",
  sql: "#EE7550",
  err: "var(--bad)",
  info: "var(--violet)",
};

interface ScenarioRun {
  scenario: Scenario;
  steps: StepResult[];
  state: "running" | "done" | "aborted";
  error?: string;
  startedAt: number;
  finishedAt?: number;
}

const copy = (text: string) => navigator.clipboard?.writeText(text).catch(() => undefined);

/** 대시보드가 보낸 요청 한 건과 그 응답 */
interface Exchange {
  method: string;
  path: string;
  requestBody: unknown;
  status: number;
  responseBody: unknown;
}

const pretty = (v: unknown) => (typeof v === "string" ? v : JSON.stringify(v, null, 2));

function statusTone(status: number): string {
  if (status >= 500) return styles.pillBad;
  if (status >= 400) return styles.pillWarn;
  return styles.pillOk;
}

/** 우측 패널의 응답 코드 · request body · response body */
function ExchangeView({ exchange, fallbackStatus }: { exchange?: Exchange; fallbackStatus: string | null }) {
  const status = exchange?.status ?? (fallbackStatus ? Number(fallbackStatus) : null);
  return (
    <section className={styles.exchange}>
      <div className={styles.exchangeRow}>
        <span className={styles.exchangeLabel}>응답 코드</span>
        {status ? (
          <span className={`${styles.pill} ${statusTone(status)}`}>
            <i />
            {status}
          </span>
        ) : (
          <span className={styles.subtle}>조회 중…</span>
        )}
      </div>
      {exchange ? (
        <>
          <details className={styles.bodyBox} open={exchange.requestBody !== undefined}>
            <summary>Request body</summary>
            <pre>{exchange.requestBody === undefined ? "(본문 없음)" : pretty(exchange.requestBody)}</pre>
          </details>
          <details className={styles.bodyBox} open>
            <summary>Response body</summary>
            <pre>{exchange.responseBody == null || exchange.responseBody === "" ? "(본문 없음)" : pretty(exchange.responseBody)}</pre>
          </details>
        </>
      ) : (
        <div className={styles.exchangeNote}>본문은 대시보드 시나리오로 보낸 요청만 볼 수 있습니다</div>
      )}
    </section>
  );
}

export default function Dashboard() {
  const [apiState, setApiState] = useState<"pending" | "up" | "down">("pending");
  const [apiError, setApiError] = useState<string | null>(null);
  const [traces, setTraces] = useState<TraceSummary[]>([]);
  const [localRows, setLocalRows] = useState<TraceSummary[]>([]);
  /** 시나리오가 보낸 요청의 본문과 응답. transaction id 로 찾는다 */
  const [exchanges, setExchanges] = useState<Record<string, Exchange>>({});
  /** 패널에 연 트레이스의 HTTP 상태(Tempo). 본문이 없는 요청도 응답 코드는 보여 준다 */
  const [replayStatus, setReplayStatus] = useState<string | null>(null);
  const [traceError, setTraceError] = useState<string | null>(null);
  const [live, setLive] = useState(false);
  const [tab, setTab] = useState<TraceTab>("all");
  const [panelOpen, setPanelOpen] = useState(false);
  const [activeTrace, setActiveTrace] = useState<string | null>(null);
  const [log, setLog] = useState<LogLine[]>([]);
  const [run, setRun] = useState<ScenarioRun | null>(null);
  const [copied, setCopied] = useState<string | null>(null);
  /** 이 시각 이전 요청은 목록에서 뺀다. 시나리오를 실행하면 DB 와 함께 목록도 비운다 */
  const [clearedAt, setClearedAt] = useState(0);
  const [sidebarWidth, setSidebarWidth] = useState(SIDEBAR_DEFAULT);
  const lineId = useRef(0);
  /** 패널에서 재생 중인 트레이스. 다른 행을 누르면 이전 재생은 그만둔다 */
  const playToken = useRef(0);

  const pushLog = useCallback((text: string, tone: LogLine["tone"], ms?: number) => {
    setLog((prev) => [...prev.slice(-199), { id: ++lineId.current, text, tone, ms }]);
  }, []);

  // ---------------------------------------------------------------- api 연결 확인
  const checkApi = useCallback(() => {
    getJson<CallGraph>("/api/graph").then(
      () => {
        setApiState("up");
        setApiError(null);
      },
      (e: Error) => {
        setApiState("down");
        setApiError(e.message);
      },
    );
  }, []);
  useEffect(checkApi, [checkApi]);

  useEffect(() => {
    const cleared = Number(readStorage(CLEARED_KEY));
    const width = Number(readStorage(SIDEBAR_KEY));
    if (cleared > 0) setClearedAt(cleared);
    if (width > 0) setSidebarWidth(clampSidebar(width));
  }, []);

  // ---------------------------------------------------------------- 최근 요청
  const loadTraces = useCallback(() => {
    getJson<TraceSummary[]>("/api/traces").then(
      (list) => {
        setTraces(list);
        setTraceError(null);
      },
      (e: Error) => setTraceError(e.message),
    );
  }, []);
  useEffect(loadTraces, [loadTraces]);

  useEffect(() => {
    if (!live) return;
    const timer = setInterval(loadTraces, 2500);
    return () => clearInterval(timer);
  }, [live, loadTraces]);

  /** Tempo 결과를 우선하고, 아직 Tempo 에 없는 시나리오 요청을 더한다 */
  const rows = useMemo(() => {
    const known = new Set(traces.map((t) => t.traceId));
    return [...traces, ...localRows.filter((t) => !known.has(t.traceId))]
      .filter((t) => t.startMs >= clearedAt)
      .sort((a, b) => b.startMs - a.startMs);
  }, [traces, localRows, clearedAt]);

  const counts = useMemo(() => {
    const c: Record<TraceTab, number> = { all: rows.length, ok: 0, rejected: 0, error: 0 };
    for (const t of rows) c[traceTab(t)]++;
    return c;
  }, [rows]);
  const visibleRows = tab === "all" ? rows : rows.filter((t) => traceTab(t) === tab);
  const activeRow = rows.find((t) => t.traceId === activeTrace) ?? null;

  // ---------------------------------------------------------------- 호출 흐름 (우측 패널)
  const fetchReplay = useCallback(async (traceId: string, token: number): Promise<TraceReplay | null> => {
    // 호출 직후에는 Tempo 에 아직 없거나 일부만 있을 수 있다. 스팬 수가 두 번 연속 같으면 다 모인 것으로 본다.
    let last: TraceReplay | null = null;
    for (let attempt = 0; attempt < 20; attempt++) {
      if (token !== playToken.current) return null;
      const res = await fetch(`/api/traces/${traceId}`, { cache: "no-store" });
      if (res.status === 200) {
        const replay = (await res.json()) as TraceReplay;
        if (last && last.spanCount === replay.spanCount) return replay;
        last = replay;
      } else if (res.status !== 202) {
        const data = await res.json().catch(() => ({}));
        throw new Error(data.error ?? `HTTP ${res.status}`);
      }
      await new Promise((r) => setTimeout(r, 700));
    }
    return last;
  }, []);

  const openTrace = useCallback(
    async (traceId: string) => {
      const token = ++playToken.current;
      setActiveTrace(traceId);
      setPanelOpen(true);
      setLog([]);
      setReplayStatus(null);
      pushLog(`trace ${traceId} 조회 중…`, "info");
      let replay: TraceReplay | null;
      try {
        replay = await fetchReplay(traceId, token);
      } catch (e) {
        if (token === playToken.current) pushLog(`trace 조회 실패: ${(e as Error).message}`, "err");
        return;
      }
      if (token !== playToken.current) return;
      if (!replay) {
        pushLog(`trace ${traceId} 를 Tempo 에서 찾지 못했습니다 (otel 프로필로 실행 중인지 확인)`, "err");
        return;
      }
      setReplayStatus(replay.httpStatus);
      pushLog(`▶ ${replay.rootName} · ${replay.httpStatus ?? "-"} · ${replay.durationMs}ms · ${replay.hops.length} hops`, "info");
      // 호출 순서대로 한 줄씩 쌓아 흐름이 보이게 한다
      for (const hop of replay.hops) {
        if (token !== playToken.current) return;
        const tone = hop.error ? "err" : hop.layer === "db" ? "sql" : "call";
        const prefix = hop.layer === "db" ? "· [sql]" : `→ [${hop.layer}]`;
        pushLog(`${prefix} ${hop.label}`, tone, hop.durationMs);
        await new Promise((r) => setTimeout(r, 90));
      }
      for (const e of replay.errorPath) pushLog(`✕ ${e.from} → ${e.to}`, "err");
    },
    [fetchReplay, pushLog],
  );

  const closePanel = useCallback(() => {
    playToken.current++;
    setPanelOpen(false);
  }, []);

  useEffect(() => {
    if (!panelOpen) return;
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && closePanel();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [panelOpen, closePanel]);

  const logBox = useRef<HTMLOListElement>(null);
  useEffect(() => {
    const el = logBox.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [log]);

  const copyId = (id: string) => {
    copy(id);
    setCopied(id);
    setTimeout(() => setCopied((c) => (c === id ? null : c)), 1200);
  };

  // ---------------------------------------------------------------- 시나리오 실행
  const runScenario = async (scenario: Scenario) => {
    const startedAt = Date.now();
    setRun({ scenario, steps: [], state: "running", startedAt });
    // DB 를 초기화하므로 목록도 이 시나리오의 요청부터 다시 보여 준다
    closePanel();
    setLocalRows([]);
    setExchanges({});
    setClearedAt(startedAt);
    writeStorage(CLEARED_KEY, String(startedAt));
    const addStep = (step: StepResult) => setRun((r) => (r ? { ...r, steps: [...r.steps, step] } : r));

    const invoke = async (req: Call): Promise<InvokeResult> => {
      const t0 = Date.now();
      const res = await fetch("/api/invoke", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(req),
      });
      const data = await res.json();
      if (!res.ok) throw new ScenarioAbort(data.error ?? `HTTP ${res.status}`);
      const result = data as InvokeResult;
      const row = localRow(req, result, t0);
      if (row) setLocalRows((prev) => [row, ...prev].slice(0, 200));
      if (result.traceId) {
        const exchange: Exchange = { method: req.method, path: req.path, requestBody: req.body, status: result.status, responseBody: result.body };
        setExchanges((prev) => ({ ...prev, [result.traceId as string]: exchange }));
      }
      return result;
    };

    const ctx: ScenarioContext = {
      async call(label, req, expect = "ok", stopOnMismatch = false) {
        const r = await invoke(req);
        const pass = judge(r, expect);
        addStep({ label, results: [r], pass, summary: summarize([r]) });
        if (!pass && stopOnMismatch) throw new ScenarioAbort(`${label} 실패 (${r.status})`);
        return r;
      },
      async parallel(label, reqs, expect) {
        const rs = await Promise.all(reqs.map(invoke));
        addStep({ label, results: rs, pass: expect(rs), summary: summarize(rs) });
        return rs;
      },
    };

    try {
      // 매번 빈 DB 에서 시작한다. 같은 시나리오를 몇 번 돌려도 id·결과가 같다
      const res = await fetch("/api/reset", { method: "POST" });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new ScenarioAbort(data.error ?? `데이터 초기화 실패 (HTTP ${res.status})`);
      const reset = data as InvokeResult;
      addStep({ label: "데이터 초기화", results: [reset], pass: true, summary: String(reset.status) });
      await scenario.run(ctx);
      setRun((r) => (r ? { ...r, state: "done", finishedAt: Date.now() } : r));
    } catch (e) {
      setRun((r) => (r ? { ...r, state: "aborted", error: (e as Error).message, finishedAt: Date.now() } : r));
    } finally {
      // Tempo 검색은 트레이스가 끝나고 몇 초 뒤에 반영된다. 그때 분류가 정확한 값으로 바뀐다
      setTimeout(loadTraces, 3000);
      setTimeout(loadTraces, 8000);
      setTimeout(loadTraces, 15000);
    }
  };

  // ---------------------------------------------------------------- 사이드바 너비
  const resizeSidebar = (width: number) => {
    const w = clampSidebar(width);
    setSidebarWidth(w);
    writeStorage(SIDEBAR_KEY, String(w));
  };

  const startResize = (e: ReactPointerEvent<HTMLDivElement>) => {
    e.preventDefault();
    const handle = e.currentTarget;
    handle.setPointerCapture(e.pointerId);
    const startX = e.clientX;
    const startW = sidebarWidth;
    let latest = startW;
    document.body.style.cursor = "col-resize";
    document.body.style.userSelect = "none";
    const move = (ev: PointerEvent) => {
      latest = clampSidebar(startW + ev.clientX - startX);
      setSidebarWidth(latest);
    };
    const up = () => {
      handle.removeEventListener("pointermove", move);
      handle.removeEventListener("pointerup", up);
      handle.removeEventListener("pointercancel", up);
      document.body.style.cursor = "";
      document.body.style.userSelect = "";
      writeStorage(SIDEBAR_KEY, String(latest));
    };
    handle.addEventListener("pointermove", move);
    handle.addEventListener("pointerup", up);
    handle.addEventListener("pointercancel", up);
  };

  const running = run?.state === "running";
  const passed = run ? run.steps.filter((s) => s.pass).length : 0;

  const stats: { key: Exclude<TraceTab, "all">; label: string; icon: ReactNode; tone: string }[] = [
    { key: "ok", label: "정상", icon: Icon.check, tone: styles.toneOk },
    { key: "rejected", label: "거절 (CLIENT · BUSINESS)", icon: Icon.ban, tone: styles.toneGray },
    { key: "error", label: "오류 (SYSTEM · CONCURRENCY)", icon: Icon.alert, tone: styles.toneBad },
  ];

  return (
    <div className={styles.shell} style={{ "--sidebar-w": `${sidebarWidth}px` } as CSSProperties}>
      {/* ------------------------------------------------------------ 사이드바 */}
      <aside className={styles.sidebar}>
        <div
          className={styles.resizer}
          role="separator"
          aria-orientation="vertical"
          aria-label="사이드바 너비 조절"
          aria-valuemin={SIDEBAR_MIN}
          aria-valuemax={SIDEBAR_MAX}
          aria-valuenow={sidebarWidth}
          tabIndex={0}
          title="드래그해 너비 조절 · 더블클릭하면 원래 크기"
          onPointerDown={startResize}
          onDoubleClick={() => resizeSidebar(SIDEBAR_DEFAULT)}
          onKeyDown={(e) => {
            if (e.key === "ArrowLeft") resizeSidebar(sidebarWidth - 16);
            if (e.key === "ArrowRight") resizeSidebar(sidebarWidth + 16);
          }}
        />
        <div className={styles.brand}>
          <span className={styles.brandMark}>{Icon.logo}</span>
          call graph
        </div>

        <div className={styles.workspace}>
          <span className={styles.workspaceAvatar}>api</span>
          <div>
            <div className={styles.workspaceName}>commerce api</div>
            <div className={styles.workspaceStatus}>
              <i className={apiState === "up" ? styles.onlineDot : apiState === "down" ? styles.offlineDot : styles.pendingDot} />
              {apiState === "up" ? "연결됨" : apiState === "down" ? "api 연결 안 됨" : "확인 중…"}
            </div>
          </div>
        </div>

        {apiError && (
          <div className={styles.errorBox}>
            {apiError}
            <button onClick={checkApi}>다시 시도</button>
          </div>
        )}

        <nav className={styles.scenarios}>
          {[
            { title: "시나리오", list: SCENARIOS },
            { title: "취약점 재현", hint: "✕ 가 나오면 취약점이 재현된 것", list: VULN_SCENARIOS },
          ].map((group) => (
            <Fragment key={group.title}>
              <div className={styles.navTitle} title={group.hint}>
                {group.title}
                {group.hint && <span className={styles.navHint}>{group.hint}</span>}
              </div>
              {group.list.map((s) => {
                const current = run?.scenario.id === s.id;
                return (
                  <button
                    key={s.id}
                    className={`${styles.scenario} ${current ? styles.scenarioOn : ""}`}
                    onClick={() => runScenario(s)}
                    disabled={running}
                    title={s.description}
                  >
                    <span className={styles.scenarioPlay}>{current && running ? <i className={styles.spinner} /> : Icon.play}</span>
                    <span className={styles.scenarioText}>
                      <span className={styles.scenarioName}>{s.name}</span>
                      <span className={styles.scenarioDesc}>{s.description}</span>
                    </span>
                  </button>
                );
              })}
            </Fragment>
          ))}
        </nav>

        <div className={styles.lastCard}>
          {run ? (
            <>
              <div className={styles.lastLabel}>
                {run.scenario.name} · {run.state === "running" ? "실행 중" : run.state === "done" ? "완료" : "중단"}
              </div>
              <div className={styles.lastValue}>
                {passed}/{run.steps.length}
                <span>
                  단계 통과
                  {run.finishedAt ? ` · ${((run.finishedAt - run.startedAt) / 1000).toFixed(1)}s` : ""}
                </span>
              </div>
              <ol className={styles.steps}>
                {run.steps.map((step, i) => (
                  <li key={i}>
                    <button
                      onClick={() => {
                        const target = step.results.find((r) => r.status >= 400) ?? step.results[0];
                        if (target?.traceId) openTrace(target.traceId);
                      }}
                    >
                      <i className={step.pass ? styles.stepPass : styles.stepFail}>{step.pass ? "✓" : "✕"}</i>
                      <span className={styles.stepLabel}>{step.label}</span>
                      <span className={styles.stepSummary}>{step.summary}</span>
                    </button>
                  </li>
                ))}
              </ol>
              {run.error && <div className={styles.lastHint}>{run.error}</div>}
            </>
          ) : (
            <>
              <div className={styles.lastLabel}>시나리오 결과</div>
              <div className={styles.lastHint}>시나리오를 누르면 api 를 차례로 호출하고, 단계별 결과가 여기에 쌓입니다</div>
            </>
          )}
        </div>
      </aside>

      {/* ------------------------------------------------------------ 본문 */}
      <main className={styles.main}>
        <header className={styles.pageHead}>
          <div>
            <h1>Call graph</h1>
            <p>
              요청 {counts.all}건, 오류 {counts.error}건
            </p>
          </div>
          <div className={styles.headActions}>
            <label className={styles.toggle}>
              <input type="checkbox" checked={live} onChange={(e) => setLive(e.target.checked)} />
              <span className={styles.toggleTrack}><i /></span>
              실시간
            </label>
            <button className={styles.ghostBtn} onClick={loadTraces}>
              {Icon.refresh}
              새로 고침
            </button>
          </div>
        </header>

        <section className={`${styles.card} ${styles.stats}`}>
          {stats.map((s) => (
            <button key={s.key} className={`${styles.stat} ${tab === s.key ? styles.statOn : ""}`} onClick={() => setTab(s.key)}>
              <span className={`${styles.statIcon} ${s.tone}`}>{s.icon}</span>
              <span>
                <span className={styles.statLabel}>{s.label}</span>
                <span className={styles.statValue}>{counts[s.key]}</span>
              </span>
            </button>
          ))}
        </section>

        <div className={`${styles.workArea} ${panelOpen ? styles.withPanel : ""}`}>
          <section className={`${styles.card} ${styles.tableCard}`}>
            <div className={styles.tabs}>
              {(Object.keys(TAB_LABEL) as TraceTab[]).map((k) => (
                <button key={k} className={tab === k ? styles.tabOn : ""} onClick={() => setTab(k)}>
                  {TAB_LABEL[k]}
                  <span className={styles.tabCount}>{counts[k]}</span>
                </button>
              ))}
            </div>
            {traceError && <div className={styles.errorBox}>{traceError}</div>}
            <div className={styles.tableScroll}>
              <table className={styles.table}>
                <thead>
                  <tr>
                    <th>API</th>
                    <th>트랜잭션 ID</th>
                    <th>요청</th>
                    <th>시각</th>
                    <th>상태</th>
                    <th>코드</th>
                    <th className={styles.num}>소요</th>
                  </tr>
                </thead>
                <tbody>
                  {visibleRows.map((t) => {
                    const [method, ...rest] = requestLabel(t.rootName).split(" ");
                    const path = rest.join(" ");
                    const pill = statusPill(t);
                    return (
                      <tr key={t.traceId} className={activeTrace === t.traceId && panelOpen ? styles.rowOn : ""} onClick={() => openTrace(t.traceId)}>
                        <td className={styles.apiName}>{rowApiName(t) ?? "–"}</td>
                        <td className={styles.tid} title={t.traceId}>{t.traceId.slice(0, 8)}…</td>
                        <td>
                          <span className={`${styles.method} ${styles["m" + method] ?? ""}`}>{method}</span>
                          <span className={styles.rowPath}>{path}</span>
                        </td>
                        <td className={styles.subtle}>{clock(t.startMs)}</td>
                        <td>
                          <span className={`${styles.pill} ${pill.cls}`}>
                            <i />
                            {pill.text}
                          </span>
                        </td>
                        <td className={t.error ? styles.codeBad : styles.subtle}>{t.code ?? "–"}</td>
                        <td className={`${styles.num} ${styles.strong}`}>{t.durationMs}ms</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
              {visibleRows.length === 0 && !traceError && (
                <div className={styles.empty}>{tab === "all" ? "요청이 없습니다. 왼쪽에서 시나리오를 실행하세요" : `${TAB_LABEL[tab]} 요청이 없습니다`}</div>
              )}
            </div>
          </section>

          {/* ---------------------------------------------------------- 상세 패널: 행을 누르면 열린다 */}
          {panelOpen && activeTrace && (
            <aside className={`${styles.card} ${styles.detail}`}>
              <div className={styles.detailHead}>
                <div className={styles.detailTitle}>
                  {(activeRow && rowApiName(activeRow)) ?? "트랜잭션"}
                </div>
                <button className={styles.iconBtn} onClick={closePanel} aria-label="닫기 (Esc)" title="닫기 (Esc)">
                  {Icon.close}
                </button>
              </div>
              <button className={styles.tidFull} onClick={() => copyId(activeTrace)} title="복사">
                <span>{activeTrace}</span>
                {copied === activeTrace ? <em>복사됨</em> : Icon.copy}
              </button>
              {activeRow && (
                <div className={styles.detailMeta}>
                  <span className={`${styles.pill} ${statusPill(activeRow).cls}`}>
                    <i />
                    {statusPill(activeRow).text}
                  </span>
                  <span className={styles.mono}>{requestLabel(activeRow.rootName)}</span>
                  <span className={styles.subtle}>{activeRow.durationMs}ms</span>
                </div>
              )}

              <ExchangeView exchange={exchanges[activeTrace]} fallbackStatus={replayStatus} />

              <div className={styles.cardHead}>
                <span className={styles.cardTitle}>호출 흐름</span>
              </div>
              <ol ref={logBox} className={styles.timeline}>
                {log.map((l) => (
                  <li key={l.id} className={styles[l.tone]}>
                    <i style={{ background: LOG_DOT[l.tone] }} />
                    <span className={styles.logText}>{l.text}</span>
                    {l.ms !== undefined && <span className={styles.ms}>{l.ms}ms</span>}
                  </li>
                ))}
              </ol>
            </aside>
          )}
        </div>
      </main>
    </div>
  );
}

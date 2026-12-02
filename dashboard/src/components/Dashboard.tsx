"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { GraphEngine, LAYER_COLORS, type LayoutMode } from "@/lib/graph-engine";
import { SAMPLE_BODIES, materialize, pathVariables } from "@/lib/samples";
import type { CallGraph, Endpoint, InvokeResult, Layer, TraceReplay, TraceSummary } from "@/lib/types";
import styles from "./Dashboard.module.css";

interface LogLine {
  id: number;
  text: string;
  tone: "call" | "sql" | "err" | "info";
  ms?: number;
}

const endpointKey = (e: Endpoint) => `${e.method} ${e.path}`;

/** Tempo 루트 스팬 이름 "http post /api/orders" → "POST /api/orders" */
/** 화면 상태를 건드리지 않는 순수 조회. 상태 반영은 호출한 쪽에서 한다. */
async function getJson<T>(url: string): Promise<T> {
  const res = await fetch(url, { cache: "no-store" });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error((data as { error?: string }).error ?? `HTTP ${res.status}`);
  return data as T;
}

function requestLabel(rootName: string): string {
  const [method, ...rest] = rootName.replace(/^http /, "").split(" ");
  return `${method.toUpperCase()} ${rest.join(" ")}`;
}
/** 요청 목록의 점 색. 서버 잘못만 빨강·주황, 정상 거절은 회색 */
function dotClass(t: TraceSummary): string {
  switch (t.category) {
    case "SYSTEM":
      return styles.dotBad;
    case "CONCURRENCY":
      return styles.dotWarn;
    case "CLIENT":
    case "BUSINESS":
      return styles.dotRejected;
    default:
      return styles.dotGood;
  }
}

const LEGEND: Layer[] = ["controller", "usecase", "service", "adapter", "db", "external"];

export default function Dashboard() {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const engineRef = useRef<GraphEngine | null>(null);
  const [graph, setGraph] = useState<CallGraph | null>(null);
  const [graphError, setGraphError] = useState<string | null>(null);
  const [mode, setMode] = useState<LayoutMode>("graph");
  const [selected, setSelected] = useState<Endpoint | null>(null);
  const [pathVars, setPathVars] = useState<Record<string, string>>({});
  const [body, setBody] = useState("");
  const [bodyError, setBodyError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [lastResult, setLastResult] = useState<InvokeResult | null>(null);
  const [traces, setTraces] = useState<TraceSummary[]>([]);
  const [traceError, setTraceError] = useState<string | null>(null);
  const [live, setLive] = useState(false);
  const [activeTrace, setActiveTrace] = useState<string | null>(null);
  const [log, setLog] = useState<LogLine[]>([]);
  const [speed, setSpeed] = useState(1);
  const seen = useRef(new Set<string>());
  const queue = useRef<string[]>([]);
  const playing = useRef(false);
  const lineId = useRef(0);

  const pushLog = useCallback((text: string, tone: LogLine["tone"], ms?: number) => {
    setLog((prev) => [...prev.slice(-199), { id: ++lineId.current, text, tone, ms }]);
  }, []);

  // ---------------------------------------------------------------- 그래프
  const applyGraph = useCallback((promise: Promise<CallGraph>) => {
    promise.then(
      (g) => {
        setGraph(g);
        setGraphError(null);
      },
      (e: Error) => setGraphError(e.message),
    );
  }, []);
  const loadGraph = useCallback(() => applyGraph(getJson<CallGraph>("/api/graph")), [applyGraph]);

  useEffect(() => {
    applyGraph(getJson<CallGraph>("/api/graph"));
  }, [applyGraph]);

  useEffect(() => {
    if (!canvasRef.current) return;
    const engine = new GraphEngine(canvasRef.current);
    engineRef.current = engine;
    return () => engine.destroy();
  }, []);

  useEffect(() => {
    if (graph) engineRef.current?.setGraph(graph);
  }, [graph]);

  useEffect(() => {
    engineRef.current?.setMode(mode);
  }, [mode]);

  useEffect(() => {
    if (engineRef.current) engineRef.current.hopDuration = 300 / speed;
  }, [speed]);

  // ---------------------------------------------------------------- 재생
  const fetchReplay = useCallback(async (traceId: string): Promise<TraceReplay | null> => {
    // 호출 직후에는 Tempo 에 아직 없거나 일부만 있을 수 있다. 스팬 수가 두 번 연속 같으면 다 모인 것으로 본다.
    let last: TraceReplay | null = null;
    for (let attempt = 0; attempt < 20; attempt++) {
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

  const playTrace = useCallback(
    async (traceId: string) => {
      const engine = engineRef.current;
      if (!engine) return;
      setActiveTrace(traceId);
      pushLog(`trace ${traceId} 수집 대기…`, "info");
      let replay: TraceReplay | null;
      try {
        replay = await fetchReplay(traceId);
      } catch (e) {
        pushLog(`trace 조회 실패: ${(e as Error).message}`, "err");
        return;
      }
      if (!replay) {
        pushLog(`trace ${traceId} 를 Tempo 에서 찾지 못했습니다 (otel 프로필로 실행 중인지 확인)`, "err");
        return;
      }
      pushLog(`▶ ${replay.rootName} · ${replay.httpStatus ?? "-"} · ${replay.durationMs}ms · ${replay.hops.length} hops`, "info");
      await engine.play(replay, ({ hop }) => {
        const tone = hop.error ? "err" : hop.layer === "db" ? "sql" : "call";
        const prefix = hop.layer === "db" ? "· [sql]" : `→ [${hop.layer}]`;
        pushLog(`${prefix} ${hop.label}`, tone, hop.durationMs);
      });
      for (const e of replay.errorPath) pushLog(`✕ ${e.from} → ${e.to}`, "err");
    },
    [fetchReplay, pushLog],
  );

  const drainQueue = useCallback(async () => {
    if (playing.current) return;
    playing.current = true;
    while (queue.current.length > 0) {
      const next = queue.current.shift() as string;
      await playTrace(next);
    }
    playing.current = false;
  }, [playTrace]);

  const enqueue = useCallback(
    (traceId: string) => {
      seen.current.add(traceId);
      queue.current.push(traceId);
      drainQueue();
    },
    [drainQueue],
  );

  // ---------------------------------------------------------------- 최근 요청 / 실시간
  const applyTraces = useCallback((promise: Promise<TraceSummary[]>): Promise<TraceSummary[]> => {
    return promise.then(
      (list) => {
        setTraces(list);
        setTraceError(null);
        return list;
      },
      (e: Error) => {
        setTraceError(e.message);
        return [];
      },
    );
  }, []);
  const loadTraces = useCallback(() => applyTraces(getJson<TraceSummary[]>("/api/traces")), [applyTraces]);

  useEffect(() => {
    // 처음 보이는 요청은 이미 지난 것으로 보고, 실시간 모드에서는 그 뒤에 들어온 것만 재생한다
    applyTraces(getJson<TraceSummary[]>("/api/traces")).then((list) =>
      list.forEach((t) => seen.current.add(t.traceId)),
    );
  }, [applyTraces]);

  useEffect(() => {
    if (!live) return;
    const timer = setInterval(async () => {
      const list = await loadTraces();
      list
        .filter((t) => !seen.current.has(t.traceId))
        .reverse()
        .forEach((t) => enqueue(t.traceId));
    }, 2500);
    return () => clearInterval(timer);
  }, [live, loadTraces, enqueue]);

  // ---------------------------------------------------------------- 엔드포인트 호출
  const select = (e: Endpoint) => {
    setSelected(e);
    const sample = SAMPLE_BODIES[endpointKey(e)];
    setBody(sample === undefined ? "" : JSON.stringify(sample, null, 2));
    setPathVars(Object.fromEntries(pathVariables(e.path).map((v) => [v, "1"])));
    setBodyError(null);
    engineRef.current?.pulse(e.controller);
  };

  const send = async () => {
    if (!selected) return;
    let parsed: unknown = undefined;
    if (body.trim()) {
      try {
        parsed = JSON.parse(materialize(body));
      } catch {
        setBodyError("본문이 올바른 JSON 이 아닙니다");
        return;
      }
    }
    for (const v of pathVariables(selected.path)) {
      if (!pathVars[v]?.trim()) {
        setBodyError(`${v} 값을 입력하세요`);
        return;
      }
    }
    setBodyError(null);
    const path = selected.path.replace(/\{(\w+)\}/g, (_, v: string) => encodeURIComponent(pathVars[v].trim()));
    setBusy(true);
    try {
      const res = await fetch("/api/invoke", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ method: selected.method, path, body: parsed }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error ?? `HTTP ${res.status}`);
      const result = data as InvokeResult;
      setLastResult(result);
      pushLog(`${selected.method} ${path} → ${result.status} (${result.durationMs}ms)`, result.status >= 400 ? "err" : "info");
      if (result.traceId) enqueue(result.traceId);
      else pushLog("응답에 X-Transaction-Id 가 없습니다", "err");
      // Tempo 검색은 트레이스가 끝나고 1~3초 뒤에 반영된다
      setTimeout(loadTraces, 1500);
      setTimeout(loadTraces, 4000);
    } catch (e) {
      pushLog(`호출 실패: ${(e as Error).message}`, "err");
    } finally {
      setBusy(false);
    }
  };

  const grouped = useMemo(() => {
    const map = new Map<string, Endpoint[]>();
    for (const e of graph?.endpoints ?? []) {
      const list = map.get(e.controller) ?? [];
      list.push(e);
      map.set(e.controller, list);
    }
    return [...map.entries()];
  }, [graph]);

  const logEnd = useRef<HTMLDivElement>(null);
  useEffect(() => {
    logEnd.current?.scrollIntoView({ block: "end" });
  }, [log]);

  return (
    <div className={styles.shell}>
      <header className={styles.top}>
        <span className={styles.brand}>call graph</span>
        <span className={styles.meta}>
          {graph ? `${graph.nodes.length} nodes · ${graph.edges.length} edges` : graphError ? "api 연결 안 됨" : "불러오는 중…"}
        </span>
        <div className={styles.legend}>
          {LEGEND.map((l) => (
            <span key={l}>
              <i style={{ background: LAYER_COLORS[l] }} />
              {l}
            </span>
          ))}
        </div>
        <label className={styles.speed}>
          속도
          <input type="range" min={0.25} max={3} step={0.25} value={speed} onChange={(e) => setSpeed(Number(e.target.value))} />
          <span>{speed}×</span>
        </label>
        <div className={styles.segment}>
          <button className={mode === "graph" ? styles.on : ""} onClick={() => setMode("graph")}>graph</button>
          <button className={mode === "neural" ? styles.on : ""} onClick={() => setMode("neural")}>neural</button>
        </div>
      </header>

      <aside className={styles.left}>
        <div className={styles.sectionTitle}>엔드포인트</div>
        {graphError && (
          <div className={styles.errorBox}>
            {graphError}
            <button onClick={loadGraph}>다시 시도</button>
          </div>
        )}
        <div className={styles.endpoints}>
          {grouped.map(([controller, list]) => (
            <div key={controller} className={styles.group}>
              <div className={styles.groupTitle}>{controller}</div>
              {list.map((e) => (
                <button
                  key={endpointKey(e)}
                  className={`${styles.endpoint} ${selected && endpointKey(selected) === endpointKey(e) ? styles.selected : ""}`}
                  onClick={() => select(e)}
                  onMouseEnter={() => engineRef.current?.setFocus(e.controller)}
                  onMouseLeave={() => engineRef.current?.setFocus(null)}
                >
                  <span className={`${styles.method} ${styles["m" + e.method] ?? ""}`}>{e.method}</span>
                  <span className={styles.path}>{e.path}</span>
                </button>
              ))}
            </div>
          ))}
        </div>

        {selected && (
          <div className={styles.request}>
            <div className={styles.sectionTitle}>
              요청 <span className={styles.handler}>{selected.handler}</span>
            </div>
            {pathVariables(selected.path).map((v) => (
              <label key={v} className={styles.field}>
                <span>{v}</span>
                <input value={pathVars[v] ?? ""} onChange={(ev) => setPathVars({ ...pathVars, [v]: ev.target.value })} />
              </label>
            ))}
            {selected.method !== "GET" && selected.method !== "DELETE" && (
              <textarea
                className={styles.body}
                value={body}
                spellCheck={false}
                onChange={(ev) => {
                  setBody(ev.target.value);
                  setBodyError(null);
                }}
                rows={8}
              />
            )}
            {bodyError && <div className={styles.fieldError}>{bodyError}</div>}
            <button className={styles.send} onClick={send} disabled={busy}>
              {busy ? "보내는 중…" : `${selected.method} 보내기`}
            </button>
            {lastResult && (
              <div className={styles.result}>
                <span className={lastResult.status >= 400 ? styles.bad : styles.good}>{lastResult.status}</span>
                <span>{lastResult.durationMs}ms</span>
                <span className={styles.tid}>{lastResult.traceId}</span>
              </div>
            )}
          </div>
        )}
      </aside>

      <main className={styles.stage}>
        <canvas ref={canvasRef} className={styles.canvas} />
        {!graph && !graphError && <div className={styles.overlay}>그래프 불러오는 중…</div>}
      </main>

      <aside className={styles.right}>
        <div className={styles.sectionTitle}>
          최근 요청
          <label className={styles.live}>
            <input type="checkbox" checked={live} onChange={(e) => setLive(e.target.checked)} />
            실시간
          </label>
          <button className={styles.refresh} onClick={loadTraces} aria-label="새로 고침">↻</button>
        </div>
        {traceError && <div className={styles.errorBox}>{traceError}</div>}
        <div className={styles.traces}>
          {traces.length === 0 && !traceError && <div className={styles.empty}>최근 15분 요청이 없습니다</div>}
          {traces.map((t) => (
            <button
              key={t.traceId}
              className={`${styles.trace} ${activeTrace === t.traceId ? styles.selected : ""}`}
              onClick={() => enqueue(t.traceId)}
            >
              <span className={dotClass(t)} title={t.category ? `${t.category} / ${t.code ?? "-"}` : "정상"} />
              <span className={styles.traceName}>{requestLabel(t.rootName)}</span>
              {t.code && <span className={t.error ? styles.codeBad : styles.code}>{t.code}</span>}
              <span className={styles.traceMs}>{t.durationMs}ms</span>
            </button>
          ))}
        </div>
        <div className={styles.sectionTitle}>
          호출 로그
          <button className={styles.refresh} onClick={() => setLog([])} aria-label="로그 지우기">✕</button>
        </div>
        <div className={styles.log}>
          {log.map((l) => (
            <div key={l.id} className={styles[l.tone]}>
              <span>{l.text}</span>
              {l.ms !== undefined && <span className={styles.ms}>{l.ms}ms</span>}
            </div>
          ))}
          <div ref={logEnd} />
        </div>
      </aside>
    </div>
  );
}

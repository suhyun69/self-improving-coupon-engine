import "server-only";
import type { Hop, Layer, TraceReplay, TraceSummary } from "@/lib/types";
import { SERVICE_NAME, TEMPO_URL } from "./config";

/** Tempo /api/v2/traces/{id} 의 OTLP JSON 중 쓰는 부분 */
interface OtlpValue {
  stringValue?: string;
  intValue?: string | number;
  boolValue?: boolean;
  doubleValue?: number;
}
interface OtlpSpan {
  spanId: string;
  parentSpanId?: string;
  name: string;
  startTimeUnixNano: string;
  endTimeUnixNano: string;
  attributes?: { key: string; value: OtlpValue }[];
  status?: { code?: string | number };
}
interface OtlpTrace {
  trace?: { resourceSpans?: { scopeSpans?: { spans?: OtlpSpan[] }[] }[] };
}

interface Span {
  id: string;
  parent: string | null;
  name: string;
  start: number; // ms
  end: number;
  attrs: Record<string, string>;
  error: boolean;
}

const LAYERS = new Set<Layer>(["controller", "usecase", "service", "adapter"]);

function attrValue(v: OtlpValue): string {
  if (v.stringValue !== undefined) return v.stringValue;
  if (v.intValue !== undefined) return String(v.intValue);
  if (v.boolValue !== undefined) return String(v.boolValue);
  if (v.doubleValue !== undefined) return String(v.doubleValue);
  return "";
}

function flatten(raw: OtlpTrace): Span[] {
  const spans: Span[] = [];
  for (const rs of raw.trace?.resourceSpans ?? []) {
    for (const ss of rs.scopeSpans ?? []) {
      for (const s of ss.spans ?? []) {
        const attrs: Record<string, string> = {};
        for (const a of s.attributes ?? []) attrs[a.key] = attrValue(a.value);
        const code = s.status?.code;
        spans.push({
          id: s.spanId,
          parent: s.parentSpanId || null,
          name: s.name,
          start: Number(BigInt(s.startTimeUnixNano) / 1000n) / 1000,
          end: Number(BigInt(s.endTimeUnixNano) / 1000n) / 1000,
          attrs,
          error: code === "STATUS_CODE_ERROR" || code === 2,
        });
      }
    }
  }
  return spans.sort((a, b) => a.start - b.start);
}

/** 스팬이 그래프의 어느 노드인가. 계층 스팬은 class 속성, SQL 스팬은 db. 나머지(HTTP, 커넥션 등)는 노드가 아니다. */
function nodeOf(span: Span): { id: string; layer: Layer; label: string } | null {
  const layer = span.attrs["layer"] as Layer | undefined;
  if (layer && LAYERS.has(layer) && span.attrs["class"]) {
    return { id: span.attrs["class"], layer, label: `${span.attrs["class"]}.${span.attrs["method"] ?? ""}` };
  }
  if (span.name === "query") {
    const sql = span.attrs["jdbc.query[0]"] ?? "sql";
    return { id: "db", layer: "db", label: sql.replace(/\s+/g, " ").slice(0, 90) };
  }
  return null;
}

/** OTLP 트레이스를 그래프 재생 순서로 바꾼다. 계층 스팬끼리의 부모-자식이 곧 노드 간 호출이다. */
export function toReplay(traceId: string, raw: OtlpTrace): TraceReplay | null {
  const spans = flatten(raw);
  if (spans.length === 0) return null;
  const byId = new Map(spans.map((s) => [s.id, s]));
  const root = spans.find((s) => !s.parent || !byId.has(s.parent)) ?? spans[0];
  const t0 = root.start;

  const nearestNodeAncestor = (s: Span): { span: Span; node: NonNullable<ReturnType<typeof nodeOf>> } | null => {
    let p = s.parent ? byId.get(s.parent) : undefined;
    while (p) {
      const node = nodeOf(p);
      if (node) return { span: p, node };
      p = p.parent ? byId.get(p.parent) : undefined;
    }
    return null;
  };

  const hops: Hop[] = [];
  const errored: { span: Span; node: string; depth: number; parentNode: string | null }[] = [];
  for (const s of spans) {
    const node = nodeOf(s);
    if (!node) continue;
    const parent = nearestNodeAncestor(s);
    hops.push({
      from: parent?.node.id ?? null,
      to: node.id,
      label: node.label,
      layer: node.layer,
      offsetMs: round(s.start - t0),
      durationMs: round(s.end - s.start),
      error: s.error,
    });
    if (s.error && node.layer !== "db") {
      let depth = 0;
      for (let p = nearestNodeAncestor(s); p; p = nearestNodeAncestor(p.span)) depth++;
      errored.push({ span: s, node: node.id, depth, parentNode: parent?.node.id ?? null });
    }
  }

  const errorPath = errored
    .sort((a, b) => b.depth - a.depth)
    .filter((e) => e.parentNode)
    .map((e) => ({ from: e.node, to: e.parentNode as string }));

  return {
    traceId,
    rootName: root.name,
    httpStatus: root.attrs["status"] ?? null,
    durationMs: round(root.end - root.start),
    spanCount: spans.length,
    hops,
    errorPath,
  };
}

const round = (n: number) => Math.round(n * 100) / 100;

export async function fetchReplay(traceId: string): Promise<TraceReplay | null> {
  const res = await fetch(`${TEMPO_URL}/api/v2/traces/${encodeURIComponent(traceId)}`, { cache: "no-store" });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Tempo ${res.status}`);
  return toReplay(traceId, (await res.json()) as OtlpTrace);
}

interface SearchResponse {
  traces?: { traceID: string; rootTraceName?: string; startTimeUnixNano: string; durationMs?: number }[];
}

async function search(q: string, sinceSeconds: number, limit: number): Promise<SearchResponse> {
  const end = Math.floor(Date.now() / 1000);
  const params = new URLSearchParams({ q, limit: String(limit), start: String(end - sinceSeconds), end: String(end) });
  const res = await fetch(`${TEMPO_URL}/api/search?${params}`, { cache: "no-store" });
  if (!res.ok) throw new Error(`Tempo search ${res.status}`);
  return (await res.json()) as SearchResponse;
}

/** 최근 요청(HTTP 서버 스팬) 목록. 실패 여부는 outcome 으로 따로 조회해 표시한다. */
export async function recentTraces(sinceSeconds = 900, limit = 30): Promise<TraceSummary[]> {
  const base = `{resource.service.name="${SERVICE_NAME}" && kind=server`;
  const [all, failed] = await Promise.all([
    search(`${base}}`, sinceSeconds, limit),
    search(`${base} && span.outcome != "SUCCESS"}`, sinceSeconds, limit),
  ]);
  const failedIds = new Set((failed.traces ?? []).map((t) => t.traceID));
  return (all.traces ?? [])
    .map((t) => ({
      traceId: t.traceID,
      rootName: t.rootTraceName ?? "(unknown)",
      startMs: Number(BigInt(t.startTimeUnixNano) / 1_000_000n),
      durationMs: t.durationMs ?? 0,
      error: failedIds.has(t.traceID),
    }))
    .sort((a, b) => b.startMs - a.startMs);
}

/** api 의 GET /internal/call-graph 응답 */
export type Layer = "controller" | "usecase" | "service" | "adapter" | "db" | "external";

export interface GraphNode {
  id: string;
  layer: Layer;
  /** adapter: 구현한 포트 이름, db: DB 이름 */
  port: string | null;
  packageName: string | null;
}

export interface GraphEdge {
  source: string;
  target: string;
}

export interface Endpoint {
  method: string;
  path: string;
  controller: string;
  handler: string;
}

export interface CallGraph {
  nodes: GraphNode[];
  edges: GraphEdge[];
  endpoints: Endpoint[];
}

/** 트레이스 한 건을 그래프 위에서 재생하기 위한 순서 있는 호출 목록 */
export interface Hop {
  /** 호출한 노드. null 이면 요청의 진입점(컨트롤러) */
  from: string | null;
  to: string;
  /** 예: "ProductService.decreaseStock" 또는 SQL 요약 */
  label: string;
  layer: Layer;
  /** 요청 시작부터의 경과(ms) */
  offsetMs: number;
  durationMs: number;
  error: boolean;
}

export interface TraceReplay {
  traceId: string;
  rootName: string;
  httpStatus: string | null;
  durationMs: number;
  spanCount: number;
  hops: Hop[];
  /** 예외가 거슬러 올라간 경로 (가장 깊은 곳 → 진입점) */
  errorPath: { from: string; to: string }[];
}

export interface TraceSummary {
  traceId: string;
  rootName: string;
  startMs: number;
  durationMs: number;
  error: boolean;
}

export interface InvokeResult {
  status: number;
  traceId: string | null;
  durationMs: number;
  body: unknown;
}

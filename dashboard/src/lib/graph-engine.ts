import type { CallGraph, Hop, Layer, TraceReplay } from "./types";

/**
 * 캔버스 그래프 엔진. Obsidian 그래프 뷰처럼 힘 기반으로 배치하고(graph),
 * 신경망처럼 계층별로 정렬할 수도 있다(neural). 트레이스를 재생하면 호출 순서대로
 * 시그널이 간선을 따라 이동하고 도착한 노드가 발화한다.
 */

export type LayoutMode = "graph" | "neural";

export const LAYER_COLORS: Record<Layer, string> = {
  controller: "#AFA9EC",
  usecase: "#85B7EB",
  service: "#5DCAA5",
  adapter: "#EF9F27",
  db: "#F0997B",
  external: "#ED93B1",
};

const LAYER_X: Record<Layer, number> = {
  controller: 0.1,
  usecase: 0.31,
  service: 0.52,
  adapter: 0.72,
  db: 0.9,
  external: 0.9,
};

const HOT = "239,159,39";
const ERR = "226,75,74";

interface Node {
  id: string;
  label: string;
  layer: Layer;
  x: number;
  y: number;
  vx: number;
  vy: number;
  r: number;
  deg: number;
  fire: number;
  err: boolean;
  /** neural 모드 목표 위치 (0..1) */
  slot: number;
}

interface Edge {
  a: Node;
  b: Node;
  heat: number;
  err: boolean;
  transient: boolean;
}

interface Spark {
  edge: Edge;
  reverse: boolean;
  err: boolean;
  t0: number;
  duration: number;
  trail: [number, number][];
  resolve: () => void;
}

interface Ring {
  node: Node;
  t: number;
  color: string;
}

export interface StepEvent {
  hop: Hop;
  index: number;
  total: number;
}

export function displayLabel(id: string, layer: Layer, port?: string | null): string {
  if (layer === "db") return port ?? "db";
  if (layer === "external") return id.replace(/^ext:/, "");
  return id.replace(/Impl$/, "");
}

export class GraphEngine {
  private ctx: CanvasRenderingContext2D;
  private nodes: Node[] = [];
  private byId = new Map<string, Node>();
  private edges: Edge[] = [];
  private edgeKey = new Map<string, Edge>();
  private sparks: Spark[] = [];
  private rings: Ring[] = [];
  private width = 0;
  private height = 0;
  private mode: LayoutMode = "graph";
  private hover: Node | null = null;
  private drag: Node | null = null;
  private focus: Set<string> | null = null;
  private raf = 0;
  private runId = 0;
  private resizeObserver: ResizeObserver;
  private font = "11px sans-serif";
  /** 시그널이 간선 하나를 지나는 시간(ms). 재생 속도 조절용 */
  hopDuration = 300;

  constructor(private canvas: HTMLCanvasElement) {
    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("canvas 2d 를 쓸 수 없습니다");
    this.ctx = ctx;
    this.font = getComputedStyle(canvas).fontFamily || "sans-serif";
    this.resizeObserver = new ResizeObserver(() => this.resize());
    this.resizeObserver.observe(canvas);
    this.resize();
    canvas.addEventListener("pointermove", this.onMove);
    canvas.addEventListener("pointerdown", this.onDown);
    canvas.addEventListener("pointerup", this.onUp);
    canvas.addEventListener("pointerleave", this.onLeave);
    const loop = () => {
      this.step();
      this.draw();
      this.raf = requestAnimationFrame(loop);
    };
    this.raf = requestAnimationFrame(loop);
  }

  destroy() {
    cancelAnimationFrame(this.raf);
    this.resizeObserver.disconnect();
    this.canvas.removeEventListener("pointermove", this.onMove);
    this.canvas.removeEventListener("pointerdown", this.onDown);
    this.canvas.removeEventListener("pointerup", this.onUp);
    this.canvas.removeEventListener("pointerleave", this.onLeave);
  }

  setGraph(graph: CallGraph) {
    const previous = new Map(this.nodes.map((n) => [n.id, n]));
    this.nodes = [];
    this.byId.clear();
    const perLayer = new Map<Layer, number>();
    const counts = new Map<Layer, number>();
    graph.nodes.forEach((n) => counts.set(n.layer, (counts.get(n.layer) ?? 0) + 1));
    for (const n of graph.nodes) {
      const i = perLayer.get(n.layer) ?? 0;
      perLayer.set(n.layer, i + 1);
      const old = previous.get(n.id);
      const node: Node = {
        id: n.id,
        label: displayLabel(n.id, n.layer, n.port),
        layer: n.layer,
        x: old?.x ?? (this.width || 1200) * LAYER_X[n.layer] + (Math.random() - 0.5) * 60,
        y: old?.y ?? (this.height || 800) * (0.1 + Math.random() * 0.8),
        vx: 0,
        vy: 0,
        r: 4,
        deg: 0,
        fire: 0,
        err: false,
        slot: (i + 1) / ((counts.get(n.layer) ?? 1) + 1),
      };
      this.nodes.push(node);
      this.byId.set(n.id, node);
    }
    // db 와 외부 시스템은 같은 열이라 neural 모드에서 겹치지 않게 슬롯을 합쳐 나눈다
    const sink = this.nodes.filter((n) => n.layer === "db" || n.layer === "external");
    sink.forEach((n, i) => (n.slot = (i + 1) / (sink.length + 1)));

    this.edges = [];
    this.edgeKey.clear();
    for (const e of graph.edges) {
      const a = this.byId.get(e.source);
      const b = this.byId.get(e.target);
      if (!a || !b) continue;
      const edge: Edge = { a, b, heat: 0, err: false, transient: false };
      this.edges.push(edge);
      this.edgeKey.set(`${a.id}>${b.id}`, edge);
      a.deg++;
      b.deg++;
    }
    this.nodes.forEach((n) => (n.r = 3.4 + Math.sqrt(n.deg) * 1.9));
  }

  setMode(mode: LayoutMode) {
    this.mode = mode;
  }

  /** 엔드포인트에 마우스를 올렸을 때처럼 특정 노드와 이웃만 밝게 */
  setFocus(id: string | null) {
    const node = id ? this.byId.get(id) : null;
    this.focus = node ? this.neighbors(node) : null;
  }

  /** 노드 하나를 발화시킨다 (진입점 표시 등) */
  pulse(id: string, error = false) {
    const n = this.byId.get(id);
    if (n) this.fire(n, error);
  }

  cancel() {
    this.runId++;
    this.sparks.forEach((s) => s.resolve());
    this.sparks = [];
  }

  /**
   * 트레이스를 재생한다. hops 순서대로 시그널을 보내고, 외부 시스템으로 이어지는 어댑터에 닿으면
   * 외부 노드까지 시그널을 이어 보낸다. 끝나면 errorPath 를 따라 빨간 시그널이 거슬러 올라간다.
   */
  async play(replay: TraceReplay, onStep?: (e: StepEvent) => void): Promise<boolean> {
    this.cancel();
    const run = this.runId;
    this.nodes.forEach((n) => (n.err = false));
    const total = replay.hops.length;
    for (let i = 0; i < total; i++) {
      if (run !== this.runId) return false;
      const hop = replay.hops[i];
      onStep?.({ hop, index: i, total });
      const to = this.byId.get(hop.to);
      if (!to) continue;
      const from = hop.from ? this.byId.get(hop.from) : undefined;
      if (from) {
        await this.spark(this.edgeBetween(from, to), false, hop.error && hop.layer === "db");
        if (run !== this.runId) return false;
      }
      this.fire(to, hop.error && hop.layer === "db");
      for (const ext of this.edges.filter((e) => e.a === to && e.b.layer === "external")) {
        await this.spark(ext, false, false);
        if (run !== this.runId) return false;
        this.fire(ext.b, false);
      }
      await sleep(30);
    }
    for (const step of replay.errorPath) {
      if (run !== this.runId) return false;
      const child = this.byId.get(step.from);
      const parent = this.byId.get(step.to);
      if (!child || !parent) continue;
      this.fire(child, true);
      await this.spark(this.edgeBetween(parent, child), true, true);
      this.fire(parent, true);
    }
    return run === this.runId;
  }

  // ------------------------------------------------------------------ 내부

  private edgeBetween(a: Node, b: Node): Edge {
    const key = `${a.id}>${b.id}`;
    let edge = this.edgeKey.get(key);
    if (!edge) {
      // 주입 관계는 없지만 실제로 이어진 호출 (예: 커밋 시점 flush 로 usecase 아래에서 실행된 SQL)
      edge = { a, b, heat: 0, err: false, transient: true };
      this.edges.push(edge);
      this.edgeKey.set(key, edge);
    }
    return edge;
  }

  private fire(n: Node, error: boolean) {
    n.fire = 1;
    if (error) n.err = true;
    this.rings.push({ node: n, t: 0, color: error ? ERR : HOT });
  }

  private spark(edge: Edge, reverse: boolean, err: boolean): Promise<void> {
    edge.heat = 1;
    edge.err = err;
    return new Promise((resolve) => {
      this.sparks.push({ edge, reverse, err, t0: performance.now(), duration: this.hopDuration, trail: [], resolve });
    });
  }

  private neighbors(n: Node) {
    const set = new Set<string>([n.id]);
    for (const e of this.edges) {
      if (e.transient) continue;
      if (e.a === n) set.add(e.b.id);
      if (e.b === n) set.add(e.a.id);
    }
    return set;
  }

  private resize() {
    const dpr = window.devicePixelRatio || 1;
    const rect = this.canvas.getBoundingClientRect();
    this.width = rect.width;
    this.height = rect.height;
    this.canvas.width = Math.round(rect.width * dpr);
    this.canvas.height = Math.round(rect.height * dpr);
    this.ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  private step() {
    const { width: W, height: H } = this;
    if (W === 0 || H === 0) return;
    // 화면 크기에 비례하는 힘. 작은 창에서도 큰 창에서도 비슷한 밀도로 퍼진다
    const scale = Math.min(W, H);
    const repulsion = 2600 * (scale / 600) ** 2;
    const cutoff = (scale * 0.45) ** 2;
    const rest = scale * 0.11;
    if (this.mode === "graph") {
      const ns = this.nodes;
      for (let i = 0; i < ns.length; i++) {
        for (let j = i + 1; j < ns.length; j++) {
          const a = ns[i];
          const b = ns[j];
          let dx = a.x - b.x;
          let dy = a.y - b.y;
          const d2 = dx * dx + dy * dy + 0.01;
          if (d2 > cutoff) continue;
          const f = repulsion / d2;
          const d = Math.sqrt(d2);
          dx /= d;
          dy /= d;
          a.vx += dx * f;
          a.vy += dy * f;
          b.vx -= dx * f;
          b.vy -= dy * f;
        }
      }
      for (const e of this.edges) {
        if (e.transient) continue;
        const dx = e.b.x - e.a.x;
        const dy = e.b.y - e.a.y;
        const d = Math.sqrt(dx * dx + dy * dy) + 0.01;
        const f = (d - rest) * 0.01;
        e.a.vx += (dx / d) * f;
        e.a.vy += (dy / d) * f;
        e.b.vx -= (dx / d) * f;
        e.b.vy -= (dy / d) * f;
      }
      for (const n of ns) {
        // 계층 열 쪽으로 당겨 왼쪽(진입)에서 오른쪽(DB·외부)으로 흐르게 하고, 세로는 가운데로 약하게 모은다
        n.vx += (LAYER_X[n.layer] * W - n.x) * 0.004;
        n.vy += (H / 2 - n.y) * 0.0015;
      }
    } else {
      for (const n of this.nodes) {
        n.vx += (LAYER_X[n.layer] * W - n.x) * 0.04;
        n.vy += (n.slot * H - n.y) * 0.04;
      }
    }
    for (const n of this.nodes) {
      if (n === this.drag) continue;
      n.vx *= 0.82;
      n.vy *= 0.82;
      // 라벨이 잘리지 않도록 좌우 여백을 둔다
      n.x = clamp(n.x + n.vx, 70, W - 70);
      n.y = clamp(n.y + n.vy, 20, H - 26);
    }
  }

  private draw() {
    const { ctx, width: W, height: H } = this;
    ctx.clearRect(0, 0, W, H);
    const focus = this.hover ? this.neighbors(this.hover) : this.focus;

    for (const e of this.edges) {
      const inFocus = focus ? focus.has(e.a.id) && focus.has(e.b.id) : false;
      if (!e.transient) {
        const alpha = focus ? (inFocus ? 0.55 : 0.05) : 0.15;
        ctx.strokeStyle = `rgba(160,168,184,${alpha})`;
        ctx.lineWidth = inFocus ? 1 : 0.7;
        line(ctx, e.a, e.b);
      }
      if (e.heat > 0.01) {
        const c = e.err ? ERR : HOT;
        ctx.strokeStyle = `rgba(${c},${e.heat * 0.85})`;
        ctx.lineWidth = 1 + e.heat * 1.6;
        if (e.transient) ctx.setLineDash([4, 4]);
        ctx.shadowColor = `rgba(${c},0.9)`;
        ctx.shadowBlur = 10 * e.heat;
        line(ctx, e.a, e.b);
        ctx.shadowBlur = 0;
        ctx.setLineDash([]);
        e.heat *= 0.988;
      }
    }

    for (const r of this.rings) {
      r.t += 0.03;
      ctx.strokeStyle = `rgba(${r.color},${Math.max(0, 0.7 - r.t)})`;
      ctx.lineWidth = 1.2;
      ctx.beginPath();
      ctx.arc(r.node.x, r.node.y, r.node.r + r.t * 28, 0, Math.PI * 2);
      ctx.stroke();
    }
    this.rings = this.rings.filter((r) => r.t <= 0.7);

    for (const n of this.nodes) {
      const dim = focus && !focus.has(n.id);
      const base = LAYER_COLORS[n.layer];
      ctx.globalAlpha = dim ? 0.16 : 1;
      ctx.shadowColor = n.err ? "#E24B4A" : base;
      ctx.shadowBlur = n.fire > 0.02 ? 22 * n.fire : focus?.has(n.id) ? 8 : 3;
      ctx.fillStyle = n.err ? "#E24B4A" : base;
      ctx.beginPath();
      ctx.arc(n.x, n.y, n.r + n.fire * 3, 0, Math.PI * 2);
      ctx.fill();
      ctx.shadowBlur = 0;
      if (n.fire > 0.02) {
        ctx.fillStyle = `rgba(255,255,255,${n.fire * 0.8})`;
        ctx.beginPath();
        ctx.arc(n.x, n.y, (n.r + n.fire * 3) * 0.45, 0, Math.PI * 2);
        ctx.fill();
      }
      n.fire *= 0.965;
      if (!dim) {
        const strong = n === this.hover || n.fire > 0.2;
        ctx.font = `${strong ? "500 12px" : "11px"} ${this.font}`;
        ctx.fillStyle = strong ? "#e6e8ec" : "rgba(174,179,189,0.75)";
        ctx.textAlign = "center";
        ctx.fillText(n.label, n.x, n.y + n.r + 13);
      }
      ctx.globalAlpha = 1;
    }

    const now = performance.now();
    for (const s of this.sparks) {
      const k = Math.min(1, (now - s.t0) / s.duration);
      const p = s.reverse ? 1 - k : k;
      const x = s.edge.a.x + (s.edge.b.x - s.edge.a.x) * p;
      const y = s.edge.a.y + (s.edge.b.y - s.edge.a.y) * p;
      s.trail.push([x, y]);
      if (s.trail.length > 14) s.trail.shift();
      const c = s.err ? ERR : "255,214,140";
      s.trail.forEach(([tx, ty], i) => {
        ctx.fillStyle = `rgba(${c},${(i / s.trail.length) * 0.5})`;
        ctx.beginPath();
        ctx.arc(tx, ty, 1 + (i / s.trail.length) * 2, 0, Math.PI * 2);
        ctx.fill();
      });
      ctx.shadowColor = `rgb(${c})`;
      ctx.shadowBlur = 16;
      ctx.fillStyle = "#fff";
      ctx.beginPath();
      ctx.arc(x, y, 3, 0, Math.PI * 2);
      ctx.fill();
      ctx.shadowBlur = 0;
      if (k >= 1) s.resolve();
    }
    this.sparks = this.sparks.filter((s) => (now - s.t0) / s.duration < 1);
  }

  private pointer(ev: PointerEvent) {
    const r = this.canvas.getBoundingClientRect();
    return { x: ev.clientX - r.left, y: ev.clientY - r.top };
  }

  private pick(p: { x: number; y: number }): Node | null {
    let best: Node | null = null;
    let bestD = Infinity;
    for (const n of this.nodes) {
      const d = (n.x - p.x) ** 2 + (n.y - p.y) ** 2;
      if (d < (n.r + 8) ** 2 && d < bestD) {
        bestD = d;
        best = n;
      }
    }
    return best;
  }

  private onMove = (ev: PointerEvent) => {
    const p = this.pointer(ev);
    if (this.drag) {
      this.drag.x = p.x;
      this.drag.y = p.y;
      this.drag.vx = this.drag.vy = 0;
      return;
    }
    this.hover = this.pick(p);
    this.canvas.style.cursor = this.hover ? "pointer" : "grab";
  };

  private onDown = (ev: PointerEvent) => {
    const n = this.pick(this.pointer(ev));
    if (n) {
      this.drag = n;
      this.canvas.setPointerCapture(ev.pointerId);
    }
  };

  private onUp = () => {
    this.drag = null;
  };

  private onLeave = () => {
    this.hover = null;
  };
}

function line(ctx: CanvasRenderingContext2D, a: Node, b: Node) {
  ctx.beginPath();
  ctx.moveTo(a.x, a.y);
  ctx.lineTo(b.x, b.y);
  ctx.stroke();
}

const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v));
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

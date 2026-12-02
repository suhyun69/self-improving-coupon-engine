import type { InvokeResult } from "@/lib/types";
import { API_URL } from "@/lib/server/config";

const METHODS = new Set(["GET", "POST", "PUT", "PATCH", "DELETE"]);

/**
 * 대시보드에서 고른 엔드포인트를 api 에 대신 호출하고, 응답 헤더의 transaction id(X-Transaction-Id)를 돌려준다.
 * 열린 프록시가 되지 않도록 설정된 api 의 /api/ 경로만 허용한다.
 */
export async function POST(request: Request) {
  let input: { method?: string; path?: string; body?: unknown };
  try {
    input = await request.json();
  } catch {
    return Response.json({ error: "요청 본문이 JSON 이 아닙니다" }, { status: 400 });
  }
  const method = (input.method ?? "").toUpperCase();
  const path = input.path ?? "";
  if (!METHODS.has(method) || !path.startsWith("/api/") || path.includes("..")) {
    return Response.json({ error: "허용하지 않는 요청입니다" }, { status: 400 });
  }

  const started = performance.now();
  let res: Response;
  try {
    res = await fetch(`${API_URL}${path}`, {
      method,
      headers: { "Content-Type": "application/json" },
      body: method === "GET" || method === "DELETE" || input.body === undefined ? undefined : JSON.stringify(input.body),
      cache: "no-store",
    });
  } catch {
    return Response.json({ error: `api(${API_URL})에 연결할 수 없습니다` }, { status: 502 });
  }
  const text = await res.text();
  let body: unknown = text;
  try {
    body = text ? JSON.parse(text) : null;
  } catch {
    /* JSON 이 아니면 문자열 그대로 */
  }
  const result: InvokeResult = {
    status: res.status,
    traceId: res.headers.get("x-transaction-id"),
    durationMs: Math.round(performance.now() - started),
    body,
  };
  return Response.json(result);
}

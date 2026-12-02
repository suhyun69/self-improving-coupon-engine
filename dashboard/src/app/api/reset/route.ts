import { API_URL } from "@/lib/server/config";

/**
 * api 의 개발용 데이터 초기화(POST /internal/data-reset)를 대신 부른다. 시나리오 실행 전에 쓴다.
 * api 를 scripts/api.sh 로 띄워야 켜져 있다(DATA_RESET_ENABLED=true).
 */
export async function POST() {
  const started = performance.now();
  let res: Response;
  try {
    res = await fetch(`${API_URL}/internal/data-reset`, { method: "POST", cache: "no-store" });
  } catch {
    return Response.json({ error: `api(${API_URL})에 연결할 수 없습니다` }, { status: 502 });
  }
  if (!res.ok) {
    return Response.json(
      { error: `데이터 초기화 실패 (HTTP ${res.status}). api 를 DATA_RESET_ENABLED=true 로 띄웠는지 확인하세요` },
      { status: 502 },
    );
  }
  return Response.json({
    status: res.status,
    traceId: res.headers.get("x-transaction-id"),
    durationMs: Math.round(performance.now() - started),
  });
}

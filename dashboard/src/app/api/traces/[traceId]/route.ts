import { connection } from "next/server";
import { fetchReplay } from "@/lib/server/tempo";

/**
 * 트레이스 한 건을 그래프 재생 순서(hops)로 바꿔 돌려준다.
 * 호출 직후에는 Tempo 에 아직 없을 수 있다. 그때는 202 {pending: true} 를 돌려주고 대시보드가 잠시 뒤 다시 부른다.
 * (404 로 돌려주면 브라우저 콘솔에 오류로 찍혀 진짜 오류와 섞인다)
 */
export async function GET(_request: Request, { params }: { params: Promise<{ traceId: string }> }) {
  await connection();
  const { traceId } = await params;
  if (!/^[0-9a-f]{16,32}$/i.test(traceId)) {
    return Response.json({ error: "traceId 형식이 아닙니다" }, { status: 400 });
  }
  try {
    const replay = await fetchReplay(traceId);
    if (!replay) return Response.json({ pending: true }, { status: 202 });
    return Response.json(replay);
  } catch (e) {
    return Response.json({ error: `Tempo 조회 실패: ${(e as Error).message}` }, { status: 502 });
  }
}

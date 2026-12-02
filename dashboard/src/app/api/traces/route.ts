import { connection } from "next/server";
import { recentTraces } from "@/lib/server/tempo";

/** 최근 요청 목록(Tempo 검색). 대시보드의 실시간 모드가 몇 초마다 부른다. */
export async function GET() {
  await connection();
  try {
    return Response.json(await recentTraces());
  } catch (e) {
    return Response.json({ error: `Tempo 조회 실패: ${(e as Error).message}` }, { status: 502 });
  }
}

import { connection } from "next/server";
import { API_URL } from "@/lib/server/config";

/** api 의 호출 그래프(빈·주입 관계·엔드포인트)를 그대로 넘긴다. */
export async function GET() {
  await connection();
  try {
    const res = await fetch(`${API_URL}/internal/call-graph`, { cache: "no-store" });
    if (!res.ok) {
      return Response.json({ error: `api 응답 ${res.status}` }, { status: 502 });
    }
    return Response.json(await res.json());
  } catch {
    return Response.json({ error: `api(${API_URL})에 연결할 수 없습니다` }, { status: 502 });
  }
}

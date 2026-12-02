"""call-trace.json 대시보드를 만든다. 수정은 이 파일에서 하고 다시 실행한다.

    python3 infra/observability/grafana/build_dashboard.py
"""
import json
from pathlib import Path

TEMPO = {"type": "tempo", "uid": "tempo"}
LOKI = {"type": "loki", "uid": "loki"}
PROM = {"type": "prometheus", "uid": "prometheus"}

DASHBOARD_UID = "api-call-trace"
# 표의 traceID 를 누르면 이 대시보드의 traceId 변수를 바꿔 아래 "선택한 호출" 영역을 채운다
SELECT_TRACE_LINK = {
    "title": "이 호출 분석",
    "url": f"/d/{DASHBOARD_UID}/call-trace?var-traceId=${{__value.raw}}&${{__url_time_range}}",
}

panels = []
next_id = 1


def panel(kind, title, grid, targets, datasource, **extra):
    global next_id
    p = {"id": next_id, "type": kind, "title": title, "gridPos": grid,
         "datasource": datasource, "targets": targets}
    p.update(extra)
    panels.append(p)
    next_id += 1
    return p


def row(title, y):
    global next_id
    panels.append({"id": next_id, "type": "row", "title": title, "collapsed": False,
                   "gridPos": {"h": 1, "w": 24, "x": 0, "y": y}, "panels": []})
    next_id += 1


def tempo_search(query, limit=50):
    return [{"refId": "A", "datasource": TEMPO, "queryType": "traceql", "query": query,
             "limit": limit, "tableType": "traces"}]


trace_link_override = {
    "matcher": {"id": "byName", "options": "Trace ID"},
    "properties": [{"id": "links", "value": [SELECT_TRACE_LINK]}],
}

# ---------------------------------------------------------------- 1. 호출 찾기
row("1. 호출 찾기 — Trace ID 를 누르면 아래에서 그 호출 하나를 분석한다", 0)
panel("table", "최근 요청", {"h": 9, "w": 12, "x": 0, "y": 1},
      tempo_search('{resource.service.name="api" && kind=server}'), TEMPO,
      fieldConfig={"defaults": {}, "overrides": [trace_link_override]})
panel("table", "실패한 요청 (4xx/5xx)", {"h": 9, "w": 12, "x": 12, "y": 1},
      tempo_search('{resource.service.name="api" && kind=server && span.outcome != "SUCCESS"}'), TEMPO,
      fieldConfig={"defaults": {}, "overrides": [trace_link_override]})
panel("table", "영향 분석: $class.$method 를 거친 호출", {"h": 8, "w": 24, "x": 0, "y": 10},
      tempo_search('{resource.service.name="api" && span.class="$class" && span.method=~"$method"}'), TEMPO,
      description="어떤 메서드(예: ProductService.decreaseStock)가 영향을 준 호출을 모두 찾는다. "
                  "상단 class / method 변수로 바꾼다. method 는 정규식.",
      fieldConfig={"defaults": {}, "overrides": [trace_link_override]})

# ---------------------------------------------------------------- 2. 선택한 호출
row("2. 선택한 호출 — traceId = $traceId", 18)
panel("traces", "호출 트리 (filter → controller → usecase → service → adapter → SQL)",
      {"h": 16, "w": 24, "x": 0, "y": 19},
      [{"refId": "A", "datasource": TEMPO, "queryType": "traceql", "query": "$traceId"}], TEMPO)
panel("logs", "이 호출의 모든 로그 (시간순)", {"h": 14, "w": 24, "x": 0, "y": 35},
      [{"refId": "A", "datasource": LOKI, "expr": '{service_name="api"} | trace_id="$traceId"',
        "queryType": "range"}], LOKI,
      options={"showTime": True, "sortOrder": "Ascending", "wrapLogMessage": True,
               "enableLogDetails": True, "dedupStrategy": "none", "showCommonLabels": False})
panel("logs", "이 호출이 실행한 SQL", {"h": 8, "w": 12, "x": 0, "y": 49},
      [{"refId": "A", "datasource": LOKI,
        "expr": '{service_name="api"} | trace_id="$traceId" | scope_name="call-trace.sql"',
        "queryType": "range"}], LOKI,
      options={"showTime": True, "sortOrder": "Ascending", "wrapLogMessage": True, "dedupStrategy": "none"})
panel("logs", "트랜잭션 · 예외", {"h": 8, "w": 12, "x": 12, "y": 49},
      [{"refId": "A", "datasource": LOKI,
        "expr": '{service_name="api"} | trace_id="$traceId" | scope_name=~"call-trace.tx|call-trace.layer" |~ "\\\\[tx\\\\]|✕"',
        "queryType": "range"}], LOKI,
      options={"showTime": True, "sortOrder": "Ascending", "wrapLogMessage": True, "dedupStrategy": "none"})

# ---------------------------------------------------------------- 3. 계층별 지표
row("3. 계층별 지표", 57)
panel("timeseries", "계층별 p95 지연 (ms)", {"h": 8, "w": 12, "x": 0, "y": 58},
      [{"refId": "A", "datasource": PROM, "legendFormat": "{{layer}}",
        "expr": 'histogram_quantile(0.95, sum by (le, layer) '
                '(rate(app_layer_call_milliseconds_bucket{job="api"}[$__rate_interval])))'}], PROM,
      fieldConfig={"defaults": {"unit": "ms"}, "overrides": []})
panel("timeseries", "HTTP 요청 수 (uri, status)", {"h": 8, "w": 12, "x": 12, "y": 58},
      [{"refId": "A", "datasource": PROM, "legendFormat": "{{method}} {{uri}} {{status}}",
        "expr": 'sum by (method, uri, status) '
                '(rate(http_server_requests_milliseconds_count{job="api"}[$__rate_interval]))'}], PROM,
      fieldConfig={"defaults": {"unit": "reqps"}, "overrides": []})
panel("table", "느린 메서드 Top 15 (p95, 선택 기간)", {"h": 9, "w": 12, "x": 0, "y": 66},
      [{"refId": "A", "datasource": PROM, "instant": True, "format": "table",
        "expr": 'topk(15, histogram_quantile(0.95, sum by (le, layer, class, method) '
                '(rate(app_layer_call_milliseconds_bucket{job="api"}[$__range]))))'}], PROM,
      fieldConfig={"defaults": {"unit": "ms"}, "overrides": []},
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True},
                                                      "renameByName": {"Value": "p95 (ms)"}}}])
panel("table", "예외가 난 메서드 (선택 기간)", {"h": 9, "w": 12, "x": 12, "y": 66},
      [{"refId": "A", "datasource": PROM, "instant": True, "format": "table",
        "expr": 'sort_desc(sum by (layer, class, method, error) '
                '(increase(app_layer_call_milliseconds_count{job="api", error!="none"}[$__range])))'}], PROM,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True},
                                                      "renameByName": {"Value": "횟수"}}}])
panel("nodeGraph", "서비스 그래프 (Tempo 가 스팬에서 만든 호출 관계)", {"h": 10, "w": 24, "x": 0, "y": 75},
      [{"refId": "A", "datasource": TEMPO, "queryType": "serviceMap"}], TEMPO)

dashboard = {
    "uid": DASHBOARD_UID,
    "title": "Call Trace — 호출 하나의 영향 분석",
    "description": "transaction id(traceId) 하나로 요청이 거친 계층·SQL·로그·지표를 본다.",
    "tags": ["api", "tracing", "otel"],
    "timezone": "browser",
    "schemaVersion": 39,
    "version": 1,
    "editable": True,
    "refresh": "",
    "time": {"from": "now-30m", "to": "now"},
    "templating": {"list": [
        {"name": "traceId", "label": "traceId (X-Transaction-Id)", "type": "textbox", "query": "",
         "current": {"text": "", "value": ""}},
        {"name": "class", "label": "class", "type": "textbox", "query": "ProductService",
         "current": {"text": "ProductService", "value": "ProductService"}},
        {"name": "method", "label": "method (정규식)", "type": "textbox", "query": ".*",
         "current": {"text": ".*", "value": ".*"}},
    ]},
    "links": [{"title": "Explore 에서 TraceQL", "type": "link", "url": "/explore", "targetBlank": True}],
    "panels": panels,
}

out = Path(__file__).parent / "dashboards" / "call-trace.json"
out.write_text(json.dumps(dashboard, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"wrote {out} ({len(panels)} panels)")

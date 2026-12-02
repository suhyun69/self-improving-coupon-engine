package com.example.api.common.logging;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 실행 중인 스프링 컨텍스트에서 호출 그래프를 만들어 돌려준다. 대시보드가 노드·간선을 그리는 데 쓴다.
 *
 * <ul>
 *   <li>노드: {@link LayerCallTracingAspect} 가 추적하는 빈(controller · usecase · service · adapter)과
 *       DB·외부 시스템</li>
 *   <li>간선: 빈이 생성자로 주입받는 관계. 어댑터가 Spring Data 리포지토리를 쓰면 DB 로,
 *       {@link ExternalSystem} 이 붙어 있으면 외부 시스템으로 잇는다</li>
 *   <li>엔드포인트: HTTP 매핑과 그것을 처리하는 컨트롤러 노드</li>
 * </ul>
 *
 * <p>노드 id 는 클래스 단순 이름이다. 스팬 속성 {@code class} 와 같은 값이라 트레이스를 그래프에 그대로 얹을 수 있다.
 * 코드에서 읽지 않고 컨텍스트에서 읽으므로 빈을 추가하면 그래프도 따라 바뀐다.
 *
 * <p>내부 진단용이다. 운영에 노출한다면 접근 제어가 필요하다.
 */
@RestController
public class CallGraphController {

    public static final String PATH = "/internal/call-graph";
    private static final String ROOT_PACKAGE = "com.example.api";
    private static final String DB_NODE = "db";

    private final ConfigurableListableBeanFactory beanFactory;
    private final RequestMappingHandlerMapping handlerMapping;
    private final String databaseName;

    public CallGraphController(ConfigurableListableBeanFactory beanFactory,
                               @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping,
                               @Value("${spring.datasource.name:db}") String databaseName) {
        this.beanFactory = beanFactory;
        this.handlerMapping = handlerMapping;
        this.databaseName = databaseName;
    }

    public record Node(String id, String layer, String port, String packageName) {
    }

    public record Edge(String source, String target) {
    }

    public record Endpoint(String method, String path, String controller, String handler) {
    }

    public record CallGraph(List<Node> nodes, List<Edge> edges, List<Endpoint> endpoints) {
    }

    @GetMapping(PATH)
    public CallGraph graph() {
        Map<String, Class<?>> beanTypes = tracedBeans();
        Map<String, Node> nodes = new LinkedHashMap<>();
        beanTypes.forEach((beanName, type) -> nodes.put(type.getSimpleName(), toNode(type)));

        Set<Edge> edges = new LinkedHashSet<>();
        boolean usesDb = false;
        for (Map.Entry<String, Class<?>> bean : beanTypes.entrySet()) {
            String source = bean.getValue().getSimpleName();
            for (String dependency : beanFactory.getDependenciesForBean(bean.getKey())) {
                Class<?> dependencyType = userType(dependency);
                if (dependencyType == null) {
                    continue;
                }
                if (beanTypes.containsKey(dependency)) {
                    edges.add(new Edge(source, dependencyType.getSimpleName()));
                } else if (Repository.class.isAssignableFrom(dependencyType)) {
                    edges.add(new Edge(source, DB_NODE));
                    usesDb = true;
                }
            }
            ExternalSystem external = AnnotatedElementUtils.findMergedAnnotation(bean.getValue(), ExternalSystem.class);
            if (external != null) {
                String id = "ext:" + external.value();
                nodes.putIfAbsent(id, new Node(id, "external", null, null));
                edges.add(new Edge(source, id));
            }
        }
        if (usesDb) {
            nodes.put(DB_NODE, new Node(DB_NODE, "db", databaseName, null));
        }
        return new CallGraph(List.copyOf(nodes.values()), List.copyOf(edges), endpoints(nodes.keySet()));
    }

    /** beanName → 실제 클래스. 계층 AOP 가 추적하는 빈만. */
    private Map<String, Class<?>> tracedBeans() {
        Map<String, Class<?>> result = new LinkedHashMap<>();
        for (String name : beanFactory.getBeanDefinitionNames()) {
            Class<?> type = userType(name);
            if (type != null && isTraced(type)) {
                result.put(name, type);
            }
        }
        return result;
    }

    /** {@link LayerCallTracingAspect} 의 포인트컷과 같은 기준. */
    private static boolean isTraced(Class<?> type) {
        String pkg = type.getPackageName();
        if (!pkg.startsWith(ROOT_PACKAGE + ".")) {
            return false;
        }
        return switch (LayerCallTracingAspect.Layer.of(pkg)) {
            case CONTROLLER -> AnnotatedElementUtils.hasAnnotation(type, RestController.class);
            case USECASE -> pkg.contains(".impl");
            case SERVICE -> AnnotatedElementUtils.hasAnnotation(type, Service.class);
            case ADAPTER -> AnnotatedElementUtils.hasAnnotation(type, Component.class);
            case OTHER -> false;
        };
    }

    private static Node toNode(Class<?> type) {
        LayerCallTracingAspect.Layer layer = LayerCallTracingAspect.Layer.of(type.getPackageName());
        String port = Arrays.stream(type.getInterfaces())
                .map(Class::getSimpleName)
                .filter(n -> n.endsWith("Port"))
                .findFirst()
                .orElse(null);
        return new Node(type.getSimpleName(), layer.label, port,
                type.getPackageName().substring(ROOT_PACKAGE.length() + 1));
    }

    private List<Endpoint> endpoints(Set<String> nodeIds) {
        List<Endpoint> result = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            String controller = ClassUtils.getUserClass(entry.getValue().getBeanType()).getSimpleName();
            if (!nodeIds.contains(controller)) {
                continue;
            }
            RequestMappingInfo info = entry.getKey();
            Set<String> paths = info.getPathPatternsCondition() == null
                    ? info.getPatternValues() : info.getPathPatternsCondition().getPatternValues();
            List<String> methods = info.getMethodsCondition().getMethods().isEmpty()
                    ? List.of("GET")
                    : info.getMethodsCondition().getMethods().stream().map(Enum::name).toList();
            for (String path : paths) {
                for (String method : methods) {
                    result.add(new Endpoint(method, path, controller,
                            controller + "." + entry.getValue().getMethod().getName()));
                }
            }
        }
        result.sort(Comparator.comparing(Endpoint::path).thenComparing(Endpoint::method));
        return result;
    }

    private Class<?> userType(String beanName) {
        try {
            Class<?> type = beanFactory.getType(beanName, false);
            return type == null ? null : ClassUtils.getUserClass(type);
        } catch (RuntimeException e) {
            return null;
        }
    }
}

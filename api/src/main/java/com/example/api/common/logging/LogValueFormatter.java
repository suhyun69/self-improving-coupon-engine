package com.example.api.common.logging;

import org.springframework.http.ResponseEntity;

import java.lang.reflect.Method;
import java.time.temporal.Temporal;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 로그에 남길 인자/반환 값을 짧고 안전한 문자열로 바꾼다.
 *
 * <ul>
 *   <li>이름이 password/secret/token 등인 파라미터는 값을 가린다.</li>
 *   <li>문자열 안의 {@code password=...} 형태도 가린다(record 의 toString 대비).</li>
 *   <li>컬렉션은 크기만, toString 이 없는 객체는 {@code 클래스명(id=..)} 으로 요약한다.</li>
 * </ul>
 */
public final class LogValueFormatter {

    static final String MASK = "****";

    private static final Pattern SENSITIVE_NAME =
            Pattern.compile("(?i).*(password|passwd|secret|token|credential|encoded).*");
    private static final Pattern SENSITIVE_IN_TEXT =
            Pattern.compile("(?i)((?:password|passwd|secret|token|encodedPassword)\\s*[=:]\\s*)[^,)\\]}\\s]+");

    private final int maxLength;

    public LogValueFormatter(int maxLength) {
        this.maxLength = maxLength;
    }

    public static boolean isSensitiveName(String name) {
        return name != null && SENSITIVE_NAME.matcher(name).matches();
    }

    public String formatArgs(String[] names, Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            String name = (names != null && i < names.length) ? names[i] : "arg" + i;
            sb.append(name).append('=');
            sb.append(isSensitiveName(name) ? MASK : format(args[i]));
        }
        return sb.toString();
    }

    public String format(Object value) {
        return truncate(mask(summarize(value)));
    }

    private String summarize(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof CharSequence || value instanceof Number || value instanceof Boolean
                || value instanceof Enum<?> || value instanceof Temporal) {
            return String.valueOf(value);
        }
        if (value instanceof Optional<?> optional) {
            return optional.map(v -> "Optional[" + summarize(v) + "]").orElse("Optional.empty");
        }
        if (value instanceof Collection<?> collection) {
            return value.getClass().getSimpleName() + "(size=" + collection.size() + ")";
        }
        if (value instanceof Map<?, ?> map) {
            return "Map(size=" + map.size() + ")";
        }
        if (value instanceof ResponseEntity<?> entity) {
            return "ResponseEntity(" + entity.getStatusCode().value() + ", " + summarize(entity.getBody()) + ")";
        }
        String packageName = value.getClass().getPackageName();
        if (packageName.startsWith("org.springframework.") || packageName.startsWith("jakarta.servlet")) {
            return value.getClass().getSimpleName();   // UriComponentsBuilder, HttpServletRequest 등 프레임워크 객체
        }
        if (value.getClass().isRecord() || hasOwnToString(value.getClass())) {
            return String.valueOf(value);
        }
        return value.getClass().getSimpleName() + idOf(value);
    }

    private static boolean hasOwnToString(Class<?> type) {
        try {
            return type.getMethod("toString").getDeclaringClass() != Object.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** 도메인 모델처럼 toString 이 없는 객체는 getId() 로 식별만 남긴다. */
    private static String idOf(Object value) {
        try {
            Method getId = value.getClass().getMethod("getId");
            return "(id=" + getId.invoke(value) + ")";
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "";
        }
    }

    private static String mask(String text) {
        return SENSITIVE_IN_TEXT.matcher(text).replaceAll("$1" + MASK);
    }

    private String truncate(String text) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "…(" + text.length() + "자)";
    }
}

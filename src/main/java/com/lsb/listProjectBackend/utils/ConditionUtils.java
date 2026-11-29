package com.lsb.listProjectBackend.utils;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * {@link ExtractionCondition} 的共用判斷邏輯，供 Spider 擷取規則與 Dataset 過濾使用。
 */
public final class ConditionUtils {

    private ConditionUtils() {
    }

    /**
     * 判斷資料是否符合條件。條件或條件類型為 null 時視為成立。
     *
     * @param condition 條件，key 為 JsonPath（或一般 key，視同 {@code $.key}）
     * @param data      資料來源
     */
    public static boolean matches(ExtractionCondition condition, DocumentContext data) {
        if (condition == null || condition.getConditionType() == null) {
            return true;
        }
        final var conditionValue = condition.getValue();
        final var value = safeRead(data, condition.getKey());
        final var ignoreCase = condition.isIgnoreCase();

        return switch (condition.getConditionType()) {
            case IF_KEY_EMPTY -> isEffectivelyEmpty(value);
            case IF_KEY_NOT_EMPTY -> !isEffectivelyEmpty(value);
            case CONTAINS -> isContains(value, conditionValue, ignoreCase);
            case NOT_CONTAINS -> !isContains(value, conditionValue, ignoreCase);
            case EQUALS -> isEquals(value, conditionValue, ignoreCase);
            case NOT_EQUALS -> !isEquals(value, conditionValue, ignoreCase);
            case MATCHES -> matchAny(value, s -> Pattern.matches(conditionValue, s));
            case NOT_MATCHES -> !matchAny(value, s -> Pattern.matches(conditionValue, s));
            case GREATER_THAN_OR_EQUAL -> compareAny(value, conditionValue, c -> c >= 0);
            case LESS_THAN_OR_EQUAL -> compareAny(value, conditionValue, c -> c <= 0);
            case ALWAYS -> true;
        };
    }

    private static Object safeRead(DocumentContext data, String key) {
        if (data == null || Utils.isBlank(key)) {
            return null;
        }
        try {
            return data.read(key);
        } catch (PathNotFoundException e) {
            return null;
        }
    }

    private static boolean isContains(Object value, String conditionValue, boolean ignoreCase) {
        if (conditionValue == null) {
            return false;
        }
        if (value instanceof List<?> list) {
            if (ignoreCase) {
                return list.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(conditionValue));
            }
            return list.contains(conditionValue);
        }
        if (value instanceof String s) {
            if (ignoreCase) {
                return s.toLowerCase().contains(conditionValue.toLowerCase());
            }
            return s.contains(conditionValue);
        }
        return false;
    }

    private static boolean isEquals(Object value, String conditionValue, boolean ignoreCase) {
        if (conditionValue == null) {
            return false;
        }
        if (value instanceof List<?> list) {
            if (ignoreCase) {
                return list.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(conditionValue));
            }
            return JsonPath.parse(value).jsonString().equals(conditionValue);
        }
        if (value instanceof String s) {
            return ignoreCase ? s.equalsIgnoreCase(conditionValue) : s.equals(conditionValue);
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value).equals(conditionValue);
        }
        return false;
    }

    private static boolean isEffectivelyEmpty(Object value) {
        if (value == null) {
            return true;
        }
        return value instanceof List<?> list ? list.isEmpty() : Utils.isBlank(String.valueOf(value));
    }

    private static boolean matchAny(Object value, Predicate<String> predicate) {
        if (value instanceof List<?> list) {
            return list.stream().anyMatch(x -> predicate.test(String.valueOf(x)));
        }
        if (value instanceof String s) {
            return predicate.test(s);
        }
        return false;
    }

    /**
     * 數值比較；值或條件無法轉為數字時不成立。列表任一元素成立即成立。
     */
    private static boolean compareAny(Object value, String conditionValue, Predicate<Integer> predicate) {
        BigDecimal target = toNumber(conditionValue);
        if (target == null || value == null) {
            return false;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(ConditionUtils::toNumber)
                    .anyMatch(x -> x != null && predicate.test(x.compareTo(target)));
        }
        BigDecimal number = toNumber(value);
        return number != null && predicate.test(number.compareTo(target));
    }

    private static BigDecimal toNumber(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

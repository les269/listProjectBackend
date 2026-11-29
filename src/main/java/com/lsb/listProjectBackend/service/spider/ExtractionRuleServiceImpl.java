package com.lsb.listProjectBackend.service.spider;

import com.jayway.jsonpath.DocumentContext;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionRule;
import com.lsb.listProjectBackend.entity.dynamic.spider.ValuePipeline;
import com.lsb.listProjectBackend.utils.ConditionUtils;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class ExtractionRuleServiceImpl implements ExtractionRuleService {

    @Override
    public List<ExtractionRule> sortedRules(List<ExtractionRule> extractionRules) {
        if (extractionRules == null || extractionRules.isEmpty()) {
            return List.of();
        }
        return extractionRules.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(rule -> rule.getSeq() == null ? Integer.MAX_VALUE : rule.getSeq()))
                .toList();
    }

    @Override
    public List<ValuePipeline> allPipelines(List<ExtractionRule> extractionRules) {
        if (extractionRules == null || extractionRules.isEmpty()) {
            return List.of();
        }
        return extractionRules.stream()
                .filter(Objects::nonNull)
                .map(ExtractionRule::getPipelines)
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public boolean checkCondition(ExtractionRule extractionRule, DocumentContext result) {
        if (extractionRule == null) {
            return true;
        }
        return ConditionUtils.matches(extractionRule.getConditionValue(), result);
    }
}

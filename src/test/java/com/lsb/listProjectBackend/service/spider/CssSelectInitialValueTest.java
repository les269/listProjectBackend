package com.lsb.listProjectBackend.service.spider;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.entity.dynamic.common.ReplaceValueMap;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionRule;
import com.lsb.listProjectBackend.entity.dynamic.spider.ValuePipeline;
import com.lsb.listProjectBackend.repository.dynamic.common.ReplaceValueMapRepository;
import com.lsb.listProjectBackend.service.common.CookieListService;
import com.lsb.listProjectBackend.service.common.HeadersService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.lsb.listProjectBackend.service.spider.ReplaceValueMapPipelineTest.replacement;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** SELECT 規則在進入 Pipelines 前，先以元素文字陣列作為第一步的輸入。 */
class CssSelectInitialValueTest {
    private static final String HTML = "<ul><li>MALE</li><li> b </li><li>a, c</li><li>a, c</li>"
            + "<a href='https://example.com/item-1'>One</a><a href='https://example.com/item-2'>Two</a></ul>";

    private final ReplaceValueMapRepository repository = mock(ReplaceValueMapRepository.class);
    private final SpiderExecutionService execution = new SpiderExecutionService(mock(CookieListService.class),
            new ExtractionRuleServiceImpl(), mock(HeadersService.class), new ReplaceValueMapLoader(repository));

    private static ValuePipeline pipeline(int seq, Global.ValuePipelineType type) {
        var pipeline = new ValuePipeline();
        pipeline.setSeq(seq);
        pipeline.setEnabled(true);
        pipeline.setType(type);
        return pipeline;
    }

    private Object extract(String selector, ValuePipeline... pipelines) {
        var rule = new ExtractionRule();
        rule.setKey("value");
        rule.setSelector(selector);
        rule.setPipelines(List.of(pipelines));
        DocumentContext result = JsonPath.parse("{}");
        execution.useCssSelect(HTML, Map.of(), Map.of(), List.of(rule), result);
        return result.read("$.value");
    }

    @Test
    void withoutPipelinesKeepsElementText() {
        assertEquals(List.of("MALE", "b", "a, c"), extract("li"));
    }

    @Test
    void replaceValueMapAsFirstStepReceivesElementText() {
        var table = new ReplaceValueMap();
        table.setName("gender");
        table.setMap(Map.of("male", "男"));
        when(repository.findAllById(any())).thenReturn(List.of(table));

        assertEquals(List.of("男", "b", "a, c"), extract("li", replacement("gender")));
    }

    @Test
    void splitTextAsFirstStepReceivesElementText() {
        var split = pipeline(1, Global.ValuePipelineType.SPLIT_TEXT);
        split.setSeparator(",");

        assertEquals(List.of("MALE", "b", "a", "c"), extract("li", split));
    }

    @Test
    void convertToCaseAsFirstStepReceivesElementText() {
        var lower = pipeline(1, Global.ValuePipelineType.CONVERT_TO_CASE);
        lower.setConvertToCaseType(Global.ConvertToCaseType.LOWER);

        assertEquals(List.of("male", "b", "a, c"), extract("li", lower));
    }

    @Test
    void firstAndLastValueStillPickElementText() {
        assertEquals("MALE", extract("li", pipeline(1, Global.ValuePipelineType.FIRST_VALUE)));
        assertEquals("a, c", extract("li", pipeline(1, Global.ValuePipelineType.LAST_VALUE)));
    }

    @Test
    void combineToStringAsFirstStepUsesElementText() {
        var combine = pipeline(1, Global.ValuePipelineType.COMBINE_TO_STRING);
        combine.setCombineToString("{{$[0]}} / {{$[1]}}");

        assertEquals("MALE / b", extract("li", combine));
    }

    @Test
    void sourcePipelinesStillOverrideInitialValue() {
        var attr = pipeline(1, Global.ValuePipelineType.EXTRACT_ATTR);
        attr.setAttributeName("href");
        var fixed = pipeline(1, Global.ValuePipelineType.FIXED_VALUE);
        fixed.setFixedValue("fixed");

        assertEquals(List.of("https://example.com/item-1", "https://example.com/item-2"), extract("a", attr));
        assertEquals("fixed", extract("li", fixed));
    }

    @Test
    void blankSelectorStartsWithNull() {
        var combine = pipeline(1, Global.ValuePipelineType.COMBINE_TO_STRING);
        combine.setCombineToString("{{$[0]}}");
        var fixed = pipeline(1, Global.ValuePipelineType.FIXED_VALUE);
        fixed.setFixedValue("fixed");

        assertEquals("", extract(null, combine));
        assertEquals("fixed", extract(null, fixed));
    }
}

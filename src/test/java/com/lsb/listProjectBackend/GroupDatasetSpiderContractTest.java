package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDataset;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

class GroupDatasetSpiderContractTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void readsAndWritesSpiderReferencesIncludingDefaultFlag() {
        var config = json.readValue("""
                {"type":"spider","byKey":"id","groupDatasetSpiderList":[
                  {"seq":1,"spiderId":"detail","label":"Details","isDefault":true,
                   "visibleJson":true,"visibleUrl":false}]}
                """, GroupDatasetConfig.class);

        assertEquals(Global.GroupDatasetConfigType.spider, config.getType());
        var spider = config.getGroupDatasetSpiderList().getFirst();
        assertEquals("detail", spider.getSpiderId());
        assertTrue(spider.isDefault());
        assertTrue(spider.isVisibleJson());
        var stored = json.readTree(json.writeValueAsString(config));
        assertTrue(stored.at("/groupDatasetSpiderList/0/isDefault").asBoolean());
        assertEquals("detail", stored.at("/groupDatasetSpiderList/0/spiderId").asText());
    }

    @Test
    void rejectsOldScrapyTypeAfterSwitchToSpider() {
        assertThrows(IllegalArgumentException.class,
                () -> Global.GroupDatasetConfigType.valueOf("scrapy"));
    }

    @Test
    void persistenceJsonRoundTripPreservesSpiderSettings() throws Exception {
        // Hibernate's JSON mapper and Spring MVC must agree on the persisted contract.
        var persistence = new com.fasterxml.jackson.databind.ObjectMapper();
        var group = persistence.readValue("""
                {"groupName":"group","config":{"type":"spider","groupDatasetSpiderList":[
                  {"spiderId":"detail","isDefault":true}]}}
                """, GroupDataset.class);
        var response = json.readTree(persistence.writeValueAsString(group));
        assertEquals("spider", response.at("/config/type").asText());
        assertTrue(response.at("/config/groupDatasetSpiderList/0/isDefault").asBoolean());
    }
}

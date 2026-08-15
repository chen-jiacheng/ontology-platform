package com.company.finance.ontology.catalog.template;

import com.company.finance.ontology.shared.NotFoundException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

@Component
public class OntologyTemplateCatalog {
    private final ObjectMapper objectMapper;

    public OntologyTemplateCatalog(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode load(String templateCode) {
        if (templateCode == null || templateCode.isBlank()) {
            var root = JsonNodeFactory.instance.objectNode();
            root.put("schemaVersion", "1.0");
            root.set("objects", JsonNodeFactory.instance.arrayNode());
            root.set("relations", JsonNodeFactory.instance.arrayNode());
            root.set("metrics", JsonNodeFactory.instance.arrayNode());
            root.set("terms", JsonNodeFactory.instance.arrayNode());
            root.set("canvas", JsonNodeFactory.instance.objectNode());
            return root;
        }
        if (!"payment_profit_analysis".equals(templateCode) && !"marketing_campaign".equals(templateCode) && !"marketing_enterprise".equals(templateCode)) {
            throw new NotFoundException("ONTOLOGY_TEMPLATE_NOT_FOUND", "本体模板不存在");
        }
        var resource = new ClassPathResource("templates/" + ("marketing_campaign".equals(templateCode)
                ? "marketing-campaign.template.json" : "marketing_enterprise".equals(templateCode)
                ? "marketing-enterprise.template.json" : "payment-profit-analysis.template.json"));
        try (var input = resource.getInputStream()) {
            return objectMapper.readTree(input);
        } catch (IOException ex) {
            throw new IllegalStateException("无法加载内置本体模板", ex);
        }
    }
}

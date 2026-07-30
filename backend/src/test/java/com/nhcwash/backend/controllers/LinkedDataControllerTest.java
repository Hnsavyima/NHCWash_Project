package com.nhcwash.backend.controllers;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.nhcwash.backend.services.LinkedDataService;

/**
 * HTTP-surface cover for the JSON-LD endpoints: the media type must really be
 * {@code application/ld+json} (not plain JSON), the documents must carry their {@code @context},
 * the language parameter must reach the service, and responses must be publicly cacheable.
 */
@ExtendWith(MockitoExtension.class)
class LinkedDataControllerTest {

    @Mock private LinkedDataService linkedDataService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new LinkedDataController(linkedDataService)).build();
    }

    private static Map<String, Object> document(String type) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("@context", "https://schema.org");
        doc.put("@type", type);
        doc.put("itemListElement", List.of());
        return doc;
    }

    @Test
    void servicesEndpointServesLdJsonWithItsContext() throws Exception {
        when(linkedDataService.servicesDocument(anyString())).thenReturn(document("ItemList"));

        mockMvc.perform(get("/api/linked-data/services"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(LinkedDataController.LD_JSON))
                .andExpect(jsonPath("$['@context']").value("https://schema.org"))
                .andExpect(jsonPath("$['@type']").value("ItemList"));
    }

    @Test
    void servicesEndpointDefaultsToFrenchAndForwardsTheRequestedLanguage() throws Exception {
        when(linkedDataService.servicesDocument(anyString())).thenReturn(document("ItemList"));

        mockMvc.perform(get("/api/linked-data/services")).andExpect(status().isOk());
        verify(linkedDataService).servicesDocument("fr");

        mockMvc.perform(get("/api/linked-data/services").param("lang", "nl")).andExpect(status().isOk());
        verify(linkedDataService).servicesDocument("nl");

        mockMvc.perform(get("/api/linked-data/services").param("lang", "de")).andExpect(status().isOk());
        verify(linkedDataService).servicesDocument("de");
    }

    @Test
    void reviewsEndpointServesLdJsonWithItsContext() throws Exception {
        when(linkedDataService.reviewsDocument()).thenReturn(document("DryCleaningOrLaundry"));

        mockMvc.perform(get("/api/linked-data/reviews"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(LinkedDataController.LD_JSON))
                .andExpect(jsonPath("$['@context']").value("https://schema.org"))
                .andExpect(jsonPath("$['@type']").value("DryCleaningOrLaundry"));
    }

    @Test
    void responsesArePubliclyCacheableSoCrawlersNeedNoRateLimiting() throws Exception {
        when(linkedDataService.servicesDocument(anyString())).thenReturn(document("ItemList"));
        when(linkedDataService.reviewsDocument()).thenReturn(document("DryCleaningOrLaundry"));

        mockMvc.perform(get("/api/linked-data/services"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=3600")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("public")));

        mockMvc.perform(get("/api/linked-data/reviews"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=900")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("public")));
    }
}

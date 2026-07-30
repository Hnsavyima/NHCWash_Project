package com.nhcwash.backend.controllers;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.nhcwash.backend.services.AtomFeedService;

/** HTTP surface of the Atom feed: media type, cacheability, and the unconfigured-origin refusal. */
@ExtendWith(MockitoExtension.class)
class AtomFeedControllerTest {

    @Mock private AtomFeedService atomFeedService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AtomFeedController(atomFeedService)).build();
    }

    @Test
    void servesAtomXmlWhenTheOriginIsConfigured() throws Exception {
        when(atomFeedService.isPublishable()).thenReturn(true);
        when(atomFeedService.render())
                .thenReturn("<?xml version=\"1.0\" encoding=\"UTF-8\"?><feed xmlns=\"http://www.w3.org/2005/Atom\"/>");

        mockMvc.perform(get("/feed.atom"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(AtomFeedController.ATOM_XML))
                .andExpect(header().string("Cache-Control", Matchers.containsString("max-age=900")))
                .andExpect(header().string("Cache-Control", Matchers.containsString("public")));
    }

    @Test
    void theRenderedDocumentDependsOnNothingFromTheIncomingRequest() throws Exception {
        when(atomFeedService.isPublishable()).thenReturn(true);
        when(atomFeedService.render()).thenReturn("<feed/>");

        // Served through a host the public origin knows nothing about (as behind a proxy).
        mockMvc.perform(get("/feed.atom").header("Host", "internal-node-7.lan:31337"))
                .andExpect(status().isOk());

        // rel="self" is built from the configured origin, so no request-derived value is passed in
        // and no internal host can leak into a published document.
        verify(atomFeedService).render();
    }

    @Test
    void refusesWithA503WhenNoPublicOriginIsConfigured() throws Exception {
        when(atomFeedService.isPublishable()).thenReturn(false);

        mockMvc.perform(get("/feed.atom"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(Matchers.containsString("NHCWASH_SITE_BASE_URL")))
                // Nothing may cache the refusal: the fix is one environment variable away.
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));

        // No document was rendered, so no placeholder identity could reach a subscriber.
        verify(atomFeedService, never()).render();
    }
}

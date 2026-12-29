package golf.web;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalyticsTest {

    @Test
    void sharedTemplateLoadsOnlySelfHostedAnalytics() throws Exception {
        var response = new MockHttpServletResponse();
        new YorkshireGolfPageTemplate().withTitle("Test").render(response.getWriter());
        var page = Jsoup.parse(response.getContentAsString());

        var scripts = page.select("script[src='https://analytics.rebelcraft.dev/tracker.js']");
        assertEquals(1, scripts.size());
        assertEquals("head", scripts.get(0).parent().tagName());
        assertTrue(scripts.get(0).hasAttr("async"));
        assertEquals("f720d1a3b9d54f21b877c83d14ac77eb", scripts.get(0).attr("data-site"));
        assertFalse(page.html().toLowerCase().contains("posthog"));
        assertFalse(page.html().toLowerCase().contains("simpleanalytics"));
    }

    @Test
    void privacyPageDisclosesSelfHostedAnalytics() throws Exception {
        var response = new MockHttpServletResponse();
        new PrivacyPage().render(Map.of(), new MockHttpServletRequest(), response);
        String text = Jsoup.parse(response.getContentAsString()).text();

        assertFalse(text.contains("Simple Analytics"));
        assertFalse(text.contains("PostHog"));
        assertTrue(text.contains("self-hosted analytics"));
        assertTrue(text.contains("page path"));
        assertTrue(text.contains("referring hostname"));
        assertTrue(text.contains("timezone"));
        assertTrue(text.contains("device type"));
        assertTrue(text.contains("browser"));
        assertTrue(text.contains("no cookies or persistent browser identifiers"));
        assertTrue(text.contains("Do Not Track"));
        assertTrue(text.contains("Essential session cookies"));
    }
}

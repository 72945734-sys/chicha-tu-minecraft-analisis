package com.elfr8d.chichatuminecraft.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebGuideServerTest {

    private static final String TEST_TOKEN = "fixed-test-token-987654321";
    private static final Pattern ASSET_REF = Pattern.compile("(?:src|href)=\"(/assets/[^\"?]+)(?:\\?[^\"]*)?\"");

    private WebGuideConfig config;
    private WebGuideServer server;
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        config = new WebGuideConfig(true, "127.0.0.1", 0, "http", "127.0.0.1", TEST_TOKEN, "", "");
        server = new WebGuideServer(() -> config, WebGuideServerTest::loadClasspathWebResource, Logger.getLogger("WebGuideTest"));
        server.start();
        client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        baseUrl = "http://127.0.0.1:" + server.getBoundPort();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void configValidatesTokenAndUrls() {
        WebGuideConfig auto = new WebGuideConfig(true, "0.0.0.0", 8164, "http", "play.example.test/", "AUTO_GENERATE", "", "");
        assertTrue(auto.needsTokenGeneration());
        assertFalse(auto.isValidStaffToken("AUTO_GENERATE"));
        assertFalse(auto.isValidStaffToken(""));
        assertEquals("http://play.example.test:8164/guia", auto.playerGuideUrl());

        WebGuideConfig valid = new WebGuideConfig(true, "0.0.0.0", 8164, "https", "play.example.test", "abc_123", "", "");
        assertTrue(valid.isValidStaffToken("abc_123"));
        assertFalse(valid.isValidStaffToken("abc_124"));
        assertEquals("https://play.example.test:8164/staff?token=abc_123", valid.staffGuideUrl());

        String gen1 = WebGuideConfig.generateSecureToken();
        String gen2 = WebGuideConfig.generateSecureToken();
        assertTrue(gen1.length() >= 32);
        assertFalse(gen1.equals(gen2));
    }

    @Test
    void rootRedirectsToPlayerGuide() throws Exception {
        HttpResponse<String> resp = get("/");
        assertEquals(302, resp.statusCode());
        assertEquals("/guia", resp.headers().firstValue("Location").orElse(""));
    }

    @Test
    void playerGuideServesInteractiveSpaWithoutPdf() throws Exception {
        HttpResponse<String> resp = get("/guia");
        assertEquals(200, resp.statusCode());
        String html = resp.body();
        assertTrue(html.contains("#/celular"));
        assertTrue(html.contains("#/forja"));
        assertTrue(html.contains("#/menus"));
        assertTrue(html.contains("phoneSimStage"));
        assertTrue(html.contains("calcBossPlayers"));
        assertTrue(html.contains("calcForgeLvl"));
        assertTrue(html.contains("/guia"));
        assertFalse(html.contains("btnPrintPdf"), "PDF button should be removed");
        assertFalse(html.contains("/pdf"), "Legacy /pdf command should be removed");
        assertFalse(html.contains("/guiastaff"), "Staff command must NOT be exposed in player guide");
        assertEquals("no-cache, must-revalidate", resp.headers().firstValue("Cache-Control").orElse(""));
        assertEquals("nosniff", resp.headers().firstValue("X-Content-Type-Options").orElse(""));
        assertEquals("no-referrer", resp.headers().firstValue("Referrer-Policy").orElse(""));
    }

    @Test
    void staffGuideRequiresTokenAndIncludesDictionaryAndAnimals() throws Exception {
        HttpResponse<String> missing = get("/staff");
        assertEquals(403, missing.statusCode());
        assertTrue(missing.body().contains("/guiastaff"));
        assertFalse(missing.body().contains("/ctm spawnboss"));
        assertEquals("no-store", missing.headers().firstValue("Cache-Control").orElse(""));

        HttpResponse<String> wrong = get("/staff?token=bad-token");
        assertEquals(403, wrong.statusCode());
        assertFalse(wrong.body().contains("/ctm spawnboss"));

        HttpResponse<String> ok = get("/staff?token=" + TEST_TOKEN);
        assertEquals(200, ok.statusCode());
        String html = ok.body();
        assertTrue(html.contains("#/diccionario"));
        assertTrue(html.contains("ctm:muki_pickaxe"));
        assertTrue(html.contains("/ctm spawnfauna cuy_tricolor"));
        assertTrue(html.contains("/ctm spawnmob chamo_skeleton"));
        assertTrue(html.contains("/ctm spawnmob gallinazo"));
        assertFalse(html.contains("/bm spawn cuy"), "Staff guide must not instruct /bm spawn for cuyes");
        assertFalse(html.contains("/bm spawn montura_"), "Staff guide must not instruct /bm spawn for mounts");
        assertTrue(html.contains("puma_andino"));
        assertTrue(html.contains("montura_condor"));
        assertTrue(html.contains("chamo_skeleton"));
        assertTrue(html.contains("gallinazo"));
        assertTrue(html.contains("/ctm settop soles"));
        assertTrue(html.contains("/lp group soporte"));
        assertTrue(html.contains("/lp group builder"));
        assertTrue(html.contains("/lp group mod"));
        assertTrue(html.contains("ctm.whitelist"));
        assertTrue(html.contains("ctm.staff"));
        assertFalse(html.contains("btnPrintPdf"), "PDF button should be removed");
        assertFalse(html.contains("/pdfstaff"), "Legacy /pdfstaff should be removed");
        assertEquals("no-store", ok.headers().firstValue("Cache-Control").orElse(""));
    }

    @Test
    void staticAssetsAndPathTraversalProtectionWork() throws Exception {
        HttpResponse<String> css = get("/assets/guide.css?v=3");
        assertEquals(200, css.statusCode());
        assertTrue(css.headers().firstValue("Content-Type").orElse("").contains("text/css"));
        assertEquals("no-cache, must-revalidate", css.headers().firstValue("Cache-Control").orElse(""));

        HttpResponse<String> js = get("/assets/guide.js?v=3");
        assertEquals(200, js.statusCode());
        assertTrue(js.headers().firstValue("Content-Type").orElse("").contains("javascript"));
        assertEquals("no-cache, must-revalidate", js.headers().firstValue("Cache-Control").orElse(""));

        HttpResponse<String> traversal = get("/assets/../../plugin.yml");
        assertTrue(traversal.statusCode() == 403 || traversal.statusCode() == 404);

        HttpResponse<String> encodedTraversal = get("/assets/%2e%2e/%2e%2e/plugin.yml");
        assertTrue(encodedTraversal.statusCode() == 403 || encodedTraversal.statusCode() == 404);
    }

    @Test
    void postMethodIsRejectedWith405() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/guia"))
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(405, resp.statusCode());
    }

    @Test
    void allReferencedAssetsInBothHtmlGuidesReturn200() throws Exception {
        Set<String> refs = new LinkedHashSet<>();
        collectAssetRefs(get("/guia").body(), refs);
        collectAssetRefs(get("/staff?token=" + TEST_TOKEN).body(), refs);
        // Also verify all themes referenced dynamically by the phone simulator
        refs.add("/assets/gui/gui_cel_preview_full.png");
        refs.add("/assets/gui/gui_cel_home_chicha.png");
        refs.add("/assets/gui/gui_cel_home_oscuro.png");

        assertTrue(refs.size() >= 35, "Expected at least 35 referenced assets, got " + refs.size());
        for (String ref : refs) {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + ref)).GET().build();
            HttpResponse<byte[]> resp = client.send(req, HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, resp.statusCode(), "Broken asset reference: " + ref);
            assertTrue(resp.body().length > 0, "Empty asset: " + ref);
        }
    }

    private static void collectAssetRefs(String html, Set<String> out) {
        Matcher m = ASSET_REF.matcher(html);
        while (m.find()) {
            out.add(m.group(1));
        }
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static byte[] loadClasspathWebResource(String relPath) {
        try (InputStream is = WebGuideServerTest.class.getClassLoader().getResourceAsStream("web/" + relPath)) {
            return is == null ? null : is.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }
}

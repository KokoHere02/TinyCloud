package org.springframework.web.servlet;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import org.apache.catalina.Context;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

/** Reads raw HTTP bytes: a HEAD-aware client could conceal an incorrectly sent body. */
public class HeadHttpIntegrationTest {
    private static Tomcat tomcat;
    private static int port;

    @BeforeClass public static void start() throws Exception {
        Path target = Files.createDirectories(Path.of("target")).toAbsolutePath();
        Path base = Files.createTempDirectory(target, "head-http-");
        Path webroot = Files.createDirectories(base.resolve("webroot"));
        tomcat = new Tomcat();
        tomcat.setBaseDir(base.toString());
        tomcat.setPort(0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        Context context = tomcat.addContext("/app", webroot.toString());
        context.setParentClassLoader(HeadHttpIntegrationTest.class.getClassLoader());
        Wrapper wrapper = Tomcat.addServlet(context, "dispatcher", new DispatcherServlet());
        wrapper.addInitParameter("contextConfigLocation", "classpath:mvc/head-options.xml");
        wrapper.setLoadOnStartup(1);
        context.addServletMappingDecoded("/", "dispatcher");
        tomcat.start();
        port = tomcat.getConnector().getLocalPort();
    }

    @AfterClass public static void stop() throws Exception {
        if (tomcat != null) {
            try { tomcat.stop(); } finally { tomcat.destroy(); }
        }
    }

    private record Reply(int status, Map<String, String> headers, byte[] body) { }

    private Reply send(String method, String path) throws Exception {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 5000);
            socket.setSoTimeout(5000);
            String request = method + " /app" + path + " HTTP/1.1\r\n"
                + "Host: 127.0.0.1:" + port + "\r\nConnection: close\r\n\r\n";
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            byte[] bytes = socket.getInputStream().readAllBytes();
            String text = new String(bytes, StandardCharsets.ISO_8859_1);
            int separator = text.indexOf("\r\n\r\n");
            assertTrue("Missing HTTP headers: " + text, separator >= 0);
            String[] lines = text.substring(0, separator).split("\r\n");
            int status = Integer.parseInt(lines[0].split(" ")[1]);
            Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                headers.put(lines[i].substring(0, colon), lines[i].substring(colon + 1).trim());
            }
            return new Reply(status, headers, Arrays.copyOfRange(bytes, separator + 4, bytes.length));
        }
    }

    @Test public void jsonHeadPreservesGetStatusAndContentTypeWithoutWireBody() throws Exception {
        Reply get = send("GET", "/json");
        Reply head = send("HEAD", "/json");
        assertEquals(201, get.status);
        assertTrue(get.body.length > 0);
        assertEquals(get.status, head.status);
        assertEquals(get.headers.get("Content-Type"), head.headers.get("Content-Type"));
        assertEquals(0, head.body.length);
    }

    @Test public void explicitHeadIsSelectedAndItsBodyIsSuppressed() throws Exception {
        Reply get = send("GET", "/explicit/a");
        Reply head = send("HEAD", "/explicit/a");
        assertEquals(201, get.status);
        assertEquals(202, head.status);
        assertEquals(0, head.body.length);
    }

    @Test public void viewRendersWithOriginalHeadMethodButNoWireBody() throws Exception {
        Reply get = send("GET", "/view");
        Reply head = send("HEAD", "/view");
        assertEquals(203, get.status);
        assertTrue(new String(get.body, StandardCharsets.UTF_8).contains("hello-view"));
        assertEquals(203, head.status);
        assertEquals("HEAD", head.headers.get("X-Request-Method"));
        assertEquals(get.headers.get("Content-Type"), head.headers.get("Content-Type"));
        assertEquals(0, head.body.length);
    }

    @Test public void headErrorsKeepStatusAndHeadersWithoutWireBody() throws Exception {
        String[] paths = {"/missing", "/post-only", "/error"};
        int[] statuses = {404, 405, 500};
        for (int i = 0; i < paths.length; i++) {
            Reply head = send("HEAD", paths[i]);
            assertEquals(paths[i], statuses[i], head.status);
            assertTrue(head.headers.get("Content-Type").startsWith("application/json"));
            assertEquals(paths[i], 0, head.body.length);
            if (statuses[i] == 405) assertEquals("POST, OPTIONS", head.headers.get("Allow"));
        }
    }
}

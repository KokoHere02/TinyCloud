package org.springframework.boot.web.servlet.context;

import java.util.Objects;

import org.springframework.boot.web.server.WebServer;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** Owns the server and stops incoming requests before destroying application beans. */
public class ServletWebServerApplicationContext extends AnnotationConfigApplicationContext {

    private WebServer webServer;

    public void setWebServer(WebServer webServer) {
        if (this.webServer != null) {
            throw new IllegalStateException("WebServer has already been configured");
        }
        this.webServer = Objects.requireNonNull(webServer);
    }

    public WebServer getWebServer() {
        return webServer;
    }

    @Override
    protected void destroyBeans() {
        Throwable failure = null;
        try {
            if (webServer != null) {
                webServer.stop();
            }
        } catch (RuntimeException | Error stopFailure) {
            failure = stopFailure;
        }
        try {
            super.destroyBeans();
        } catch (RuntimeException | Error destroyFailure) {
            if (failure == null) {
                failure = destroyFailure;
            } else if (failure != destroyFailure) {
                failure.addSuppressed(destroyFailure);
            }
        }
        if (failure instanceof RuntimeException exception) {
            throw exception;
        }
        if (failure instanceof Error error) {
            throw error;
        }
    }
}

package org.springframework.testfixture.beans;

import org.springframework.beans.factory.InitializingBean;

public class CircularServiceImpl implements CircularService, InitializingBean {
    private CircularClient client;
    private boolean initialized;

    public void setClient(CircularClient client) {
        this.client = client;
    }

    @Override
    public CircularClient getClient() {
        return client;
    }

    @Override
    public boolean isInitialized() {
        return initialized;
    }

    @Override
    public void afterPropertiesSet() {
        initialized = true;
    }

    @Override
    public String greet() {
        return "hello";
    }
}

package org.springframework.testfixture.beans;

public class CircularClient {
    private CircularService service;

    public CircularService getService() {
        return service;
    }

    public void setService(CircularService service) {
        this.service = service;
    }
}

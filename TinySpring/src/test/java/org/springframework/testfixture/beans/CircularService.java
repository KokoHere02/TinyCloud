package org.springframework.testfixture.beans;

public interface CircularService {
    CircularClient getClient();

    boolean isInitialized();

    String greet();
}

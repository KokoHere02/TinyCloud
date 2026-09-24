package org.springframework.testfixture.aop;

import java.io.IOException;

public interface RegressionService {
    String convert(String value);
    String convert(Integer value);
    String inherited();
    void failRuntime();
    void failChecked() throws IOException;
}
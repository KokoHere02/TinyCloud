package org.springframework.testfixture.aop;

import java.io.IOException;

public class RegressionServiceImpl extends RegressionServiceBase implements RegressionService {
    private final IllegalStateException runtimeFailure = new IllegalStateException("business failure");
    private final IOException checkedFailure = new IOException("checked business failure");

    public IllegalStateException getRuntimeFailure() { return runtimeFailure; }
    public IOException getCheckedFailure() { return checkedFailure; }

    @Override
    public String convert(String value) { return "string:" + value; }

    @Override
    public String convert(Integer value) { return "integer:" + value; }

    @Override
    public void failRuntime() { throw runtimeFailure; }

    @Override
    public void failChecked() throws IOException { throw checkedFailure; }
}
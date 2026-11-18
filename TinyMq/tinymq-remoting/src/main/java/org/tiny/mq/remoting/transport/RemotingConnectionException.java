package org.tiny.mq.remoting.transport;

import java.io.IOException;

public class RemotingConnectionException extends IOException {
    RemotingConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}

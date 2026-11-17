package org.tiny.mq.remoting.transport;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

import static org.junit.Assert.*;

public class RemotingClientLifecycleTest {
    @Test
    public void closeFailsPendingRequestAndPreventsRestart() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (ServerSocket server = new ServerSocket(0)) {
            CountDownLatch received = new CountDownLatch(1);
            Future<?> peer = executor.submit(() -> {
                try (Socket socket = server.accept();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                    if (reader.readLine() != null) received.countDown();
                    while (reader.readLine() != null) { }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            RemotingClient client = new RemotingClient("127.0.0.1", server.getLocalPort());
            try {
                client.connect();
                try {
                    client.connect();
                    fail("second start must fail");
                } catch (IllegalStateException expected) { }
                Future<Exception> request = executor.submit(() -> {
                    try {
                        client.invokeSync(1, new byte[0], 30000);
                        return null;
                    } catch (Exception e) {
                        return e;
                    }
                });
                assertTrue(received.await(5, TimeUnit.SECONDS));
                client.close();
                assertNotNull(request.get(5, TimeUnit.SECONDS));
                try {
                    client.connect();
                    fail("closed client must not restart");
                } catch (IllegalStateException expected) { }
                peer.get(5, TimeUnit.SECONDS);
            } finally {
                client.close();
            }
        } finally {
            executor.shutdownNow();
        }
    }
}

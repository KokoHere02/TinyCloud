package org.tiny.mq.remoting.transport;

import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.junit.Test;

import static org.junit.Assert.*;

public class RemotingServerLifecycleTest {
    @Test
    public void closeReleasesConnectionAndPreservesInterrupt() throws Exception {
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) {
            port = reservation.getLocalPort();
        }
        CountDownLatch received = new CountDownLatch(1);
        RemotingServer server = new RemotingServer(port, () -> new SimpleChannelInboundHandler<String>() {
            @Override protected void messageReceived(ChannelHandlerContext ctx, String msg) {
                received.countDown();
            }
        });
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            try {
                server.awaitShutdown();
                fail("not started");
            } catch (IllegalStateException expected) { }
            server.start();
            try (Socket socket = new Socket("127.0.0.1", port)) {
                socket.setSoTimeout(5000);
                socket.getOutputStream().write("hello\n".getBytes(StandardCharsets.UTF_8));
                socket.getOutputStream().flush();
                assertTrue(received.await(5, TimeUnit.SECONDS));
                Future<?> waiter = executor.submit(() -> {
                    try { server.awaitShutdown(); }
                    catch (InterruptedException e) { throw new RuntimeException(e); }
                });
                Thread.currentThread().interrupt();
                try {
                    server.close();
                    assertTrue(Thread.currentThread().isInterrupted());
                } finally {
                    Thread.interrupted();
                }
                assertEquals(-1, socket.getInputStream().read());
                waiter.get(5, TimeUnit.SECONDS);
                try (ServerSocket rebound = new ServerSocket(port)) {
                    assertEquals(port, rebound.getLocalPort());
                }
            }
        } finally {
            Thread.interrupted();
            server.close();
            executor.shutdownNow();
        }
    }
}

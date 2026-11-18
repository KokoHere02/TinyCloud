package org.tiny.mq.remoting.transport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LineBasedFrameDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import org.tiny.mq.common.protocol.ProtocolLimits;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.remoting.codec.JsonCodec;

/**
 * @author hch
 * @date 2026/11/3
 */
public class RemotingClient {

	private final String host;
	private final int port;
	private final Object lifecycleLock = new Object();
	private enum State { NEW, STARTING, STARTED, CLOSED }
	private State state = State.NEW;
	private Channel channel;
	private EventLoopGroup group;
	private final AtomicLong requestIdGenerator = new AtomicLong();
	private final ConcurrentMap<Long, CompletableFuture<RemotingCommand>> pending =
		new ConcurrentHashMap<>();

	public RemotingClient(String host, int port) {
		this.host = host;
		this.port = port;
	}

	public void connect() throws Exception {
		synchronized (lifecycleLock) {
			if (state != State.NEW) {
				throw new IllegalStateException("客户端只能启动一次");
			}
			state = State.STARTING;
			group = new NioEventLoopGroup();
			try {
				Bootstrap bootstrap = new Bootstrap();
				bootstrap.group(group)
					.channel(NioSocketChannel.class)
					.handler(new ChannelInitializer<SocketChannel>() {
						@Override
						protected void initChannel(SocketChannel channel) throws Exception {
							channel.pipeline()
								.addLast(new LineBasedFrameDecoder(ProtocolLimits.MAX_FRAME_BYTES))
								.addLast(new StringDecoder(StandardCharsets.UTF_8))
								.addLast(new StringEncoder(StandardCharsets.UTF_8))
								.addLast(new ClientHandler());
						}
					});
				channel = bootstrap.connect(host, port)
					.sync()
					.channel();
				state = State.STARTED;
			} catch (Exception e) {
				state = State.CLOSED;
				group.shutdownGracefully();
				throw e;
			}
		}
	}

	public RemotingCommand invokeSync(
		int requestCode,
		byte[] body,
		long timeoutMillis
	) throws Exception {
		if (timeoutMillis <= 0) {
			throw new IllegalArgumentException("timeoutMillis 必须大于 0");
		}

		long requestId = requestIdGenerator.incrementAndGet();
		RemotingCommand request = new RemotingCommand(requestCode, requestId, body);
		byte[] encoded = JsonCodec.encode(request);
		if (encoded.length > ProtocolLimits.MAX_FRAME_BYTES) {
			throw new IllegalArgumentException("请求超过最大网络帧大小");
		}
		CompletableFuture<RemotingCommand> future = new CompletableFuture<>();
		try {
			String requestJson = new String(encoded, StandardCharsets.UTF_8);
			synchronized (lifecycleLock) {
				if (channel == null) {
					throw new IllegalStateException("客户端尚未连接或连接已关闭");
				}
				if (state != State.STARTED || !channel.isActive()) {
					throw new RemotingConnectionException("与服务端的连接已断开", null);
				}
				if (channel.eventLoop().inEventLoop()) {
					throw new IllegalStateException("不能在 Netty I/O 线程中同步等待响应");
				}
				if (pending.putIfAbsent(requestId, future) != null) {
					throw new IllegalStateException("requestId 已被使用: " + requestId);
				}
				channel.writeAndFlush(requestJson + "\n")
				.addListener(result -> {
					if (!result.isSuccess()) {
						future.completeExceptionally(result.cause());
					}
				});
			}
			return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw e;
		} catch (ExecutionException e) {
			throw new RemotingConnectionException("请求发送或接收失败", e.getCause());
		} catch (TimeoutException e) {
			throw new TimeoutException("请求超时，requestId=" + requestId);
		} finally {
			pending.remove(requestId, future);
		}
	}

	public void write(String message) {
		synchronized (lifecycleLock) {
			if (state != State.STARTED || channel == null || !channel.isActive()) {
				throw new IllegalStateException("客户端尚未连接或连接已关闭");
			}
			channel.writeAndFlush(message + "\n");
		}
	}

	public void close() throws Exception {
		Channel channelToClose;
		EventLoopGroup groupToClose;
		synchronized (lifecycleLock) {
			state = State.CLOSED;
			failPending(new IOException("客户端已关闭"));
			channelToClose = channel;
			groupToClose = group;
			channel = null;
			group = null;
		}
		try {
			if (channelToClose != null) {
				channelToClose.close().sync();
			}
		} finally {
			if (groupToClose != null) {
				groupToClose.shutdownGracefully().sync();
			}
		}
	}

	private void failPending(Throwable cause) {
		pending.forEach((requestId, future) -> {
			if (pending.remove(requestId, future)) {
				future.completeExceptionally(cause);
			}
		});
	}

	private class ClientHandler extends SimpleChannelInboundHandler<String> {

		@Override
		protected void messageReceived(ChannelHandlerContext ctx, String msg) throws Exception {
			try {
				RemotingCommand response = JsonCodec.decode(
					msg.getBytes(StandardCharsets.UTF_8),
					RemotingCommand.class
				);
				if (response == null || response.getRequestId() == null) {
					throw new IOException("服务端响应缺少 requestId");
				}
				CompletableFuture<RemotingCommand> future =
					pending.get(response.getRequestId());
				if (future != null) {
					future.complete(response);
				}
			} catch (Exception e) {
				synchronized (lifecycleLock) {
					state = State.CLOSED;
					failPending(e);
				}
				ctx.close();
			}
		}



		@Override
		public void channelInactive(ChannelHandlerContext ctx) throws Exception {
			synchronized (lifecycleLock) {
				state = State.CLOSED;
				failPending(new IOException("与服务端的连接已断开"));
			}
			super.channelInactive(ctx);
		}

		@Override
		public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
			synchronized (lifecycleLock) {
				state = State.CLOSED;
				failPending(cause);
			}
			ctx.close();
		}

	}

}

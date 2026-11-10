package org.tiny.mq.remoting.transport;

import java.nio.charset.StandardCharsets;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LineBasedFrameDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.util.concurrent.GlobalEventExecutor;
import io.netty.util.concurrent.Future;
import org.tiny.mq.common.protocol.ProtocolLimits;

/**
 * @author hch
 * @date 2026/11/3
 */
public class RemotingServer {

	private final int port;
	private final Supplier<? extends ChannelHandler> handlerFactory;

	private EventLoopGroup bossGroup;
	private EventLoopGroup workerGroup;
	private Channel serverChannel;

	private final ChannelGroup childChannels =
		new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

	private final Object lifecycleLock = new Object();
	private boolean started;
	private boolean closed;

	public RemotingServer(int port, Supplier<? extends ChannelHandler> handlerFactory) {
		this.port = port;
		this.handlerFactory = handlerFactory;
	}

	public void close() throws Exception {
		Channel currentServer;
		EventLoopGroup currentBoss;
		EventLoopGroup currentWorker;

		synchronized (lifecycleLock) {
			if (closed) {
				return;
			}

			// 先阻止正在初始化的连接加入并继续处理
			closed = true;

			currentServer = serverChannel;
			currentBoss = bossGroup;
			currentWorker = workerGroup;
		}

		// 先发起所有关闭操作，再等待结果，避免某一步失败导致其他资源未关闭。
		List<Future<?>> closeFutures = new ArrayList<>();
		List<Throwable> failures = new ArrayList<>();
		if (currentServer != null) {
			startClose(closeFutures, failures, currentServer::close);
		}
		startClose(closeFutures, failures, childChannels::close);
		if (currentBoss != null) {
			startClose(closeFutures, failures, currentBoss::shutdownGracefully);
		}
		if (currentWorker != null) {
			startClose(closeFutures, failures, currentWorker::shutdownGracefully);
		}
		for (Future<?> future : closeFutures) {
			try {
				future.awaitUninterruptibly();
				if (!future.isSuccess()) {
					failures.add(future.cause() != null ? future.cause()
						: new IllegalStateException("关闭操作未成功完成"));
				}
			} catch (RuntimeException e) {
				failures.add(e);
			}
		}
		if (!failures.isEmpty()) {
			Exception failure = new Exception("服务端关闭失败");
			failures.forEach(failure::addSuppressed);
			throw failure;
		}
	}

	private static void startClose(List<Future<?>> futures, List<Throwable> failures,
			Supplier<? extends Future<?>> operation) {
		try {
			futures.add(operation.get());
		} catch (RuntimeException e) {
			failures.add(e);
		}
	}

	public void awaitShutdown() throws InterruptedException {
		Channel currentServer;
		synchronized (lifecycleLock) {
			if (!started || serverChannel == null) {
				throw new IllegalStateException("服务端尚未启动");
			}
			currentServer = serverChannel;
		}
		currentServer.closeFuture().sync();
	}

	/** 停止接受新连接；现有连接由 close() 关闭。 */
	public void stopAccepting() {
		Channel currentServer;
		synchronized (lifecycleLock) { currentServer = serverChannel; }
		if (currentServer != null) currentServer.close().awaitUninterruptibly();
	}

	/** 返回服务端实际绑定的端口，包括使用 0 自动分配的端口。 */
	public int getLocalPort() {
		synchronized (lifecycleLock) {
			if (!started || closed || serverChannel == null) {
				throw new IllegalStateException("服务端未运行");
			}
			return ((InetSocketAddress) serverChannel.localAddress()).getPort();
		}
	}
	public void start() throws Exception {
		synchronized (lifecycleLock) {
			if (started || closed) {
				throw new IllegalStateException("服务端不能重复启动");
			}

			bossGroup = new NioEventLoopGroup(1);
			workerGroup = new NioEventLoopGroup();

			try {
				ServerBootstrap bootstrap = new ServerBootstrap();
				bootstrap.group(bossGroup, workerGroup)
					.channel(NioServerSocketChannel.class)
					.childOption(ChannelOption.TCP_NODELAY, true)
					.childHandler(new ChannelInitializer<SocketChannel>() {
						@Override
						protected void initChannel(SocketChannel channel) {
							synchronized (lifecycleLock) {
								if (closed) {
									channel.close();
									return;
								}

								childChannels.add(channel);
							}

							channel.pipeline()
								.addLast(new LineBasedFrameDecoder(
									ProtocolLimits.MAX_FRAME_BYTES))
								.addLast(new StringDecoder(StandardCharsets.UTF_8))
								.addLast(new StringEncoder(StandardCharsets.UTF_8))
								.addLast(handlerFactory.get());
						}
					});

				serverChannel = bootstrap.bind(port).sync().channel();
				started = true;
			} catch (Exception e) {
				closed = true;
				bossGroup.shutdownGracefully();
				workerGroup.shutdownGracefully();
				throw e;
			}
		}
	}

}

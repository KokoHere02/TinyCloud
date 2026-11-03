package org.tiny.mq.remotion;

import java.nio.charset.StandardCharsets;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LineBasedFrameDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;

/**
 * @author hch
 * @date 2026/11/3
 */
public class RemotingServer {

	private final int port;
	private final SimpleChannelInboundHandler handler;

	public RemotingServer(int port, SimpleChannelInboundHandler handler) {
		this.port = port;
		this.handler = handler;
	}

	public void start() throws Exception {
		EventLoopGroup bossGroup = new NioEventLoopGroup(1);

		EventLoopGroup workerGroup = new NioEventLoopGroup();
		try {
			ServerBootstrap bootstrap = new ServerBootstrap();

			bootstrap.group(bossGroup, workerGroup)
				.channel(NioServerSocketChannel.class)
				.childOption(ChannelOption.TCP_NODELAY, true)
				.childHandler(new ChannelInitializer<SocketChannel>() {
					@Override
					protected void initChannel(SocketChannel channel) {
						channel.pipeline()
							.addLast(new LineBasedFrameDecoder(1024))
							.addLast(new StringDecoder(StandardCharsets.UTF_8))
							.addLast(new StringEncoder(StandardCharsets.UTF_8))
							.addLast(handler);
					}
				});

			Channel serverChannel = bootstrap.bind(port).sync().channel();

			System.out.println("服务端启动，监听端口 "+ port);
			serverChannel.closeFuture().sync();
		} finally  {
			bossGroup.shutdownGracefully();
			workerGroup.shutdownGracefully();
		}
	}

}
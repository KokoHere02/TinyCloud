package org.tiny.mq.remotion;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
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
import org.tiny.mq.common.ProtocolLimits;

/**
 * @author hch
 * @date 2026/11/3
 */
public class RemotingClient {

	private final String host;
	private final int port;
	private Channel channel;
	private List<ChannelHandler> channelHandlers = new ArrayList<>();
	private EventLoopGroup group;

	public RemotingClient(String host, int port) {
		this.host = host;
		this.port = port;
	}

	public void start() throws Exception {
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
			for (ChannelHandler handler : channelHandlers) {
				bootstrap.handler(handler);
			}
			channel = bootstrap.connect(host, port)
				.sync()
				.channel();
		} catch (Exception e) {
			group.shutdownGracefully();
			throw e;
		}
	}

	public void write(String message) {
		channel.writeAndFlush(message + "\n");
	}

	public void close() throws Exception {
		if (channel != null) {
			channel.close().sync();
		}
		if (group != null) {
			group.shutdownGracefully().sync();
		}
	}

	private static class ClientHandler extends SimpleChannelInboundHandler<String> {

		@Override
		protected void messageReceived(ChannelHandlerContext ctx, String msg) throws Exception {
			System.out.println("收到服务端响应：" + msg);
		}

		@Override
		public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
			cause.printStackTrace();
		}

	}

}
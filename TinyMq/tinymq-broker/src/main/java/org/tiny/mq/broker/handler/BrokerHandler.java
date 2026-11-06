package org.tiny.mq.broker.handler;

import org.tiny.mq.broker.processor.BrokerProcessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

/**
 * @author hch
 * @date 2026/11/5
 */
public class BrokerHandler extends SimpleChannelInboundHandler<String> {

	private final BrokerProcessor processor;

	public BrokerHandler(BrokerProcessor brokerProcessor) {
		this.processor = brokerProcessor;
	}

	@Override
	protected void messageReceived(ChannelHandlerContext ctx, String msg) throws Exception {
		final RemotingCommand request;

		try {
			request = JsonCodec.decode(
				msg.getBytes(StandardCharsets.UTF_8),
				RemotingCommand.class
			);
			if (request == null || request.getRequestId() == null) {
				ctx.close();
				return;
			}
		} catch (JacksonException | IOException e) {
			ctx.close();
			return;
		}

		RemotingCommand response = processor.process(request);
		byte[] responseBytes = JsonCodec.encode(response);
		String responseJson = new String(responseBytes, StandardCharsets.UTF_8);

		ctx.writeAndFlush(responseJson + "\n");

	}

	@Override
	public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
		cause.printStackTrace();
		ctx.close();
	}

}
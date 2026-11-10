package org.tiny.mq.broker.handler;

import org.tiny.mq.broker.processor.BrokerProcessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

/**
 * @author hch
 * @date 2026/11/5
 */
public class BrokerHandler extends SimpleChannelInboundHandler<String> {
	private static final Logger LOGGER = Logger.getLogger(BrokerHandler.class.getName());

	private final BrokerProcessor processor;
	private final Executor executor;

	public BrokerHandler(BrokerProcessor brokerProcessor) {
		this(brokerProcessor, Runnable::run);
	}

	public BrokerHandler(BrokerProcessor brokerProcessor, Executor executor) {
		this.processor = brokerProcessor;
		this.executor = executor;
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

		try {
			executor.execute(() -> writeResponse(ctx, processor.process(request)));
		} catch (RejectedExecutionException e) {
			writeResponse(ctx, new RemotingCommand(ResponseCode.SERVER_BUSY, request.getRequestId(),
				JsonCodec.encode("服务繁忙，请稍后重试")));
		}
	}

	private void writeResponse(ChannelHandlerContext ctx, RemotingCommand response) {
		byte[] responseBytes = JsonCodec.encode(response);
		String responseJson = new String(responseBytes, StandardCharsets.UTF_8);

		ctx.writeAndFlush(responseJson + "\n");

	}

	@Override
	public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
		LOGGER.log(Level.WARNING, "Broker 连接发生错误", cause);
		ctx.close();
	}

}

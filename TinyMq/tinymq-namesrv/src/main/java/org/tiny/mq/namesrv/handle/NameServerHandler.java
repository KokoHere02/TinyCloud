package org.tiny.mq.namesrv.handle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.namesrv.processor.NameServerProcessor;
import org.tiny.mq.remoting.codec.JsonCodec;
import tools.jackson.core.JacksonException;

/**
 * @author hch
 * @date 2026/11/13
 */
public class NameServerHandler extends SimpleChannelInboundHandler<String> {

	private final NameServerProcessor processor;
	private final Executor executor;

	public NameServerHandler(NameServerProcessor processor, Executor executor) {
		this.processor = processor;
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

}

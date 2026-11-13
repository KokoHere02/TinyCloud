package org.tiny.mq.namesrv.handle;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.namesrv.processor.NameServerProcessor;

/**
 * @author hch
 * @date 2026/11/13
 */
public class NameServerHandler extends SimpleChannelInboundHandler<RemotingCommand> {

	private final NameServerProcessor processor;

	public NameServerHandler(NameServerProcessor processor) {
		this.processor = processor;
	}

	@Override
	protected void messageReceived(ChannelHandlerContext ctx, RemotingCommand msg) throws Exception {

	}

}
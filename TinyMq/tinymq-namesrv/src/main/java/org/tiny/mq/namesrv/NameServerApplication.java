package org.tiny.mq.namesrv;

import java.util.function.Supplier;

import io.netty.channel.ChannelHandler;
import org.tiny.mq.remoting.transport.RemotingServer;

public class NameServerApplication {
	public static void main(String[] args) {
		RouteManager routeManager = new RouteManager();
	}
}
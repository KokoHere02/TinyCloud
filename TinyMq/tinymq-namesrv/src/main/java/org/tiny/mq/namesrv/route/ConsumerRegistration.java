package org.tiny.mq.namesrv.route;

import java.util.Set;

record ConsumerRegistration(Set<String> topics, long lastHeartbeatTime) {}

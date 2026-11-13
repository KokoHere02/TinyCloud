package org.tiny.mq.common.protocol.request;

public class TopicRouteInfo {

    private String topic;

    private int queueCount;

    public TopicRouteInfo() {
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public int getQueueCount() {
        return queueCount;
    }

    public void setQueueCount(int queueCount) {
        this.queueCount = queueCount;
    }

}
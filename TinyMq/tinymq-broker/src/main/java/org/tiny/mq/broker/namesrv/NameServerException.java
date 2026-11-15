package org.tiny.mq.broker.namesrv;

import org.tiny.mq.common.protocol.RemotingCommand;
import org.tiny.mq.common.protocol.ResponseCode;
import org.tiny.mq.remoting.codec.JsonCodec;

/** NameServer 返回的非成功响应。 */
public class NameServerException extends Exception {
    private final int responseCode;
    public NameServerException(int responseCode, String message) {
        super(message);
        this.responseCode = responseCode;
    }
    public int getResponseCode() { return responseCode; }

    public static NameServerException fromResponse(RemotingCommand response) {
        int code = response.getCode();
        String description = switch (code) {
            case ResponseCode.INVALID_REQUEST -> "请求参数或格式不合法";
            case ResponseCode.BROKER_NOT_REGISTERED -> "Broker 未注册或注册已过期";
            case ResponseCode.BROKER_INSTANCE_CONFLICT -> "Broker 名称或实例冲突";
            case ResponseCode.SERVER_BUSY -> "NameServer 繁忙";
            case ResponseCode.INTERNAL_ERROR, ResponseCode.SYSTEM_ERROR -> "NameServer 内部错误";
            case ResponseCode.TOPIC_NOT_FOUND -> "Topic 不存在";
            default -> "NameServer 返回未知错误";
        };
        String detail = null;
        if (response.getBody() != null && response.getBody().length > 0) {
            try { detail = JsonCodec.decode(response.getBody(), String.class); }
            catch (Exception ignored) { /* 使用响应码对应的信息 */ }
        }
        String message = "[code=" + code + "] " + description;
        if (detail != null && !detail.isBlank()) message += "：" + detail;
        return new NameServerException(code, message);
    }
}

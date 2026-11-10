package org.tiny.mq.broker.store.file;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.zip.CRC32;

import static org.tiny.mq.common.protocol.ProtocolLimits.*;

/**
 * @author hch
 * @date 2026/11/9
 */
public class MessageRecordCodec {

	private static final int MAGIC = 0x544D5131; // TMQ1

	private static final int HEADER_SIZE =
		Integer.BYTES * 3;

	private MessageRecordCodec() {
	}

	public static ByteBuffer encode(byte[] body) {
		if (body == null) {
			throw new IllegalArgumentException("消息体不能为空");
		}
		if (body.length > MAX_MESSAGE_BODY_BYTES) {
			throw new IllegalArgumentException("消息体过大");
		}
		ByteBuffer buffer = ByteBuffer
			.allocate(HEADER_SIZE + body.length)
			.order(ByteOrder.BIG_ENDIAN);
		buffer.putInt(MAGIC);
		buffer.putInt(body.length);
		buffer.putInt(calculateCrc(body));
		buffer.put(body);
		buffer.flip();
		return buffer;
	}

	public static DecodedRecord read(
		FileChannel channel,
		long position,
		long fileSize
	) throws IOException {
		if (position < 0 || position > fileSize) {
			throw new IOException("消息记录位置不合法：" + position);
		}
		long remaining = fileSize - position;
		if (remaining < HEADER_SIZE) {
			throw new IncompleteRecordException(
				"消息记录头部不完整，position=" + position
			);
		}
		ByteBuffer header = ByteBuffer
			.allocate(HEADER_SIZE)
			.order(ByteOrder.BIG_ENDIAN);
		readFully(channel, header, position);
		header.flip();
		int magic = header.getInt();
		int bodyLength = header.getInt();
		int expectedCrc = header.getInt();
		if (magic != MAGIC) {
			throw new IOException(
				"消息记录 magic 不合法，position=" + position
			);
		}
		if (bodyLength < 0 || bodyLength > MAX_MESSAGE_BODY_BYTES) {
			throw new IOException(
				"消息长度不合法，position=" + position
					+ ", bodyLength=" + bodyLength
			);
		}
		long recordSize = (long) HEADER_SIZE + bodyLength;
		if (remaining < recordSize) {
			throw new IncompleteRecordException(
				"消息记录内容不完整，position=" + position
			);
		}
		byte[] body = new byte[bodyLength];

		if (bodyLength > 0) {
			ByteBuffer bodyBuffer = ByteBuffer.wrap(body);
			readFully(channel, bodyBuffer, position + HEADER_SIZE);
		}
		int actualCrc = calculateCrc(body);

		if (actualCrc != expectedCrc) {
			throw new IOException(
				"消息 CRC 校验失败，position=" + position
			);
		}
		return new DecodedRecord(body, position + recordSize);
	}

	private static void readFully(
		FileChannel channel,
		ByteBuffer buffer,
		long position
	) throws IOException {
		long currentPosition = position;

		while (buffer.hasRemaining()) {
			int count = channel.read(buffer, currentPosition);

			if (count < 0) {
				throw new IOException("读取消息记录时意外到达文件末尾");
			}
			if (count == 0) {
				throw new IOException("读取消息记录时没有取得进度");
			}

			currentPosition += count;
		}
	}

	private static int calculateCrc(byte[] body) {
		CRC32 crc32 = new CRC32();
		crc32.update(body);
		return (int) crc32.getValue();
	}

	public record DecodedRecord(byte[] body, long nextPosition) {
	}

	public static final class IncompleteRecordException extends IOException {
		public IncompleteRecordException(String message) { super(message); }
	}
}

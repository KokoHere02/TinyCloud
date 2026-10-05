package org.springframework.web.util;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * @author hch
 * @date 2026/10/5
 */
public final class PathVariableDecoder {

	private PathVariableDecoder() {
	}

	public static String decode(String value) {
		StringBuilder result = new StringBuilder();
		for (int i = 0; i < value.length();) {
			char ch = value.charAt(i);
			if (ch != '%') {
				result.append(ch);
				i++;
				continue;
			}
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			while (i < value.length() && value.charAt(i) == '%') {
				if (i + 2 >= value.length()) {
					throw new IllegalArgumentException(
						"Incomplete percent encoding in path variable");
				}
				int high = hexValue(value.charAt(i + 1));
				int low = hexValue(value.charAt(i + 2));
				if (high < 0 || low < 0) {
					throw new IllegalArgumentException(
						"Invalid percent encoding in path variable");
				}
				bytes.write((high << 4) | low);
				i += 3;
			}
			try {
				String decoded = StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(bytes.toByteArray()))
					.toString();

				result.append(decoded);
			} catch (CharacterCodingException ex) {
				throw new IllegalArgumentException(
					"Invalid UTF-8 encoding in path variable", ex);
			}
		}
		return result.toString();

	}
	private static int hexValue(char ch) {
		if (ch >= '0' && ch <= '9') {
			return ch - '0';
		}
		if (ch >= 'a' && ch <= 'f') {
			return ch - 'a' + 10;
		}
		if (ch >= 'A' && ch <= 'F') {
			return ch - 'A' + 10;
		}
		return -1;
	}



}
package org.springframework.core.convert.converter;

import java.util.Set;

/**
 * @author hch
 * @date 2026/9/10
 */
public interface GenericConverter {

	Set<ConvertiblePair> getConvertibleTypes();

	Object convert(Object source, Class sourceType, Class targetType);

	public static final class ConvertiblePair {

		private Class<?> sourceType;

		private Class<?> targetType;

		public ConvertiblePair(Class<?> sourceType, Class<?> targetType) {
			this.sourceType = sourceType;
			this.targetType = targetType;
		}

		public Class<?> getSourceType() {
			return sourceType;
		}

		public Class<?> getTargetType() {
			return targetType;
		}

		public boolean equals(Object obj) {
			if (this == obj) return true;

			if (obj == null || obj.getClass() != ConvertiblePair.class) {
				return false;
			}

			ConvertiblePair other = (ConvertiblePair) obj;
			return other.getSourceType().equals(this.sourceType) && other.getTargetType().equals(this.getTargetType());
		}

		@Override
		public int hashCode() {
			return this.sourceType.hashCode() * 31 + this.targetType.hashCode();
		}

	}

}

package org.batis.scripting.xmltags;

/**
 * @author hch
 * @date 2026/9/29
 */
public interface SqlNode {
	void apply(DynamicContext context);
}

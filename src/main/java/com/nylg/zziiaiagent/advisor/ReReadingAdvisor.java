package com.nylg.zziiaiagent.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.prompt.PromptTemplate;

import java.util.Map;

/**
 * 自定义 Re-Reading（重读）Advisor，用于提升大型语言模型的推理能力。
 * <p>
 * 该 Advisor 在请求发送给 AI 之前，对用户消息进行增强：
 * 通过将原始问题重复一遍（以固定模板格式），引导模型先“重新阅读”问题，
 * 有助于减少误解、增强上下文理解，从而提高回答质量。
 *
 * @author YourName
 * @since 1.0.0
 * @see BaseAdvisor
 */
public class ReReadingAdvisor implements BaseAdvisor {

	/**
	 * 默认的重读增强模板，包含两个相同的用户问题占位符。
	 * 第一个直接展示问题，第二个带“Read the question again:”前缀，引导模型重新关注。
	 * Read the question again 再次阅读问题
	 */
	private static final String DEFAULT_RE2_ADVISE_TEMPLATE = """
            {re2_input_query}
            Read the question again: {re2_input_query}
            """;

	/**
	 * 实际使用的增强模板，可通过构造器自定义。
	 */
	private final String re2AdviseTemplate;

	/**
	 * Advisor 执行顺序，数值越小优先级越高，默认为 0。
	 */
	private int order = 0;

	/**
	 * 使用默认模板构造 ReReadingAdvisor。
	 */
	public ReReadingAdvisor() {
		this(DEFAULT_RE2_ADVISE_TEMPLATE);
	}

	/**
	 * 使用自定义模板构造 ReReadingAdvisor。
	 *
	 * @param re2AdviseTemplate 自定义的增强模板，必须包含占位符 {@code {re2_input_query}}
	 *                           用于接收用户原始问题。
	 */
	public ReReadingAdvisor(String re2AdviseTemplate) {
		this.re2AdviseTemplate = re2AdviseTemplate;
	}

	/**
	 * 在请求执行前进行增强处理。
	 * <p>
	 * 提取当前请求中的用户消息文本，使用模板生成一段增强文本，
	 * 然后将该增强文本作为新的用户消息，替换原有用户消息。
	 * 这样，AI 在处理时会收到“原始问题 + 重读指令”的组合输入。
	 * </p>
	 *
	 * @param chatClientRequest 当前请求对象（包含原始提示词）
	 * @param advisorChain      调用链（用于后续处理）
	 * @return 增强后的请求对象（用户消息已被替换）
	 */
	@Override
	public ChatClientRequest before(ChatClientRequest chatClientRequest, AdvisorChain advisorChain) {
		// 获取原始用户问题文本
		String originalUserText = chatClientRequest.prompt().getUserMessage().getText();

		// 使用模板和变量生成增强文本
		String augmentedUserText = PromptTemplate.builder()
				.template(this.re2AdviseTemplate)
				.variables(Map.of("re2_input_query", originalUserText))
				.build()
				.render();

		// 构建新的请求：用增强文本替换原有用户消息
		return chatClientRequest.mutate()
				.prompt(chatClientRequest.prompt().augmentUserMessage(augmentedUserText))
				.build();
	}

	/**
	 * 请求执行后的处理（本实现无额外操作，直接返回原始响应）。
	 * @param chatClientResponse AI 返回的响应对象
	 * @param advisorChain       调用链
	 * @return 未修改的原始响应对象
	 */
	@Override
	public ChatClientResponse after(ChatClientResponse chatClientResponse, AdvisorChain advisorChain) {
		// 不做任何修改，直接返回
		return chatClientResponse;
	}

	/**
	 * 获取当前 Advisor 的执行顺序。
	 *
	 * @return 顺序值（默认 0）
	 */
	@Override
	public int getOrder() {
		return this.order;
	}

	/**
	 * 设置执行顺序（链式编程风格）。
	 *
	 * @param order 新的顺序值（数值越小优先级越高）
	 * @return 当前 Advisor 实例，便于链式调用
	 */
	public ReReadingAdvisor withOrder(int order) {
		this.order = order;
		return this;
	}
}
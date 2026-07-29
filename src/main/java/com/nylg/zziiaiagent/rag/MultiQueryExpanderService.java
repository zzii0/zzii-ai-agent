package com.nylg.zziiaiagent.rag;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.expansion.MultiQueryExpander;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * RAG 查询扩展器：将用户问题扩展为多个相关查询。
 */
@Component
@ConditionalOnProperty(name = "app.rag.local-vectorstore.enabled", havingValue = "true", matchIfMissing = true)
public class MultiQueryExpanderService {

    private final ChatClient.Builder chatClientBuilder;

    public MultiQueryExpanderService(ChatModel dashscopeChatModel) {
        this.chatClientBuilder = ChatClient.builder(dashscopeChatModel);
    }

    public List<Query> expand(String query) {
        MultiQueryExpander queryExpander = MultiQueryExpander.builder()
                .chatClientBuilder(chatClientBuilder)
                .numberOfQueries(3)
                .build();
        return queryExpander.expand(new Query(query));
    }
}

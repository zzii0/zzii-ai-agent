package com.nylg.zziiaiagent.rag;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.RewriteQueryTransformer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@ConditionalOnProperty(name = "app.rag.local-vectorstore.enabled", havingValue = "true", matchIfMissing = true)
@Component
public class QueryRewrite {

    private final QueryTransformer rewriteQueryTransformer;

    public QueryRewrite(ChatModel dashscopeChatModel){
        ChatClient.Builder builder = ChatClient.builder(dashscopeChatModel);
        //创建重写查询转换器
        rewriteQueryTransformer=RewriteQueryTransformer.builder()
                .chatClientBuilder(builder)
                .build();
    }

    public String rewrite(String prompt){
        Query query = new Query(prompt);
        //重写查询
        Query transform = rewriteQueryTransformer.transform(query);
        return transform.text();

    }

}

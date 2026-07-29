package com.nylg.zziiaiagent.rag;

import jakarta.annotation.Resource;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;


/**
 * 恋爱大师向量数据库配置（初始化基于内存的向量数据库 Bean）
 * 可通过 app.rag.local-vectorstore.enabled=false 关闭，避免启动时 Embedding 开销。
 */
@Configuration
@ConditionalOnProperty(name = "app.rag.local-vectorstore.enabled", havingValue = "true", matchIfMissing = true)
public class LoveAppVectorStoreConfig {

    @Resource
    private LoveAppDocumentLoader loveAppDocumentLoader;

    // 基于文档元信息自动生成关键词增强器
    @Resource
    private MyKeywordMetadataEnricher myKeywordMetadataEnricher;

    @Bean
    public VectorStore loveAppVectorstore(EmbeddingModel dashscopeEmbeddingModel){
        SimpleVectorStore simpleVectorStore = SimpleVectorStore.builder(dashscopeEmbeddingModel).build();
        List<Document> documents = loveAppDocumentLoader.loadMarkDowns();
        //AI自动生成文档元信息
        List<Document> documentList = myKeywordMetadataEnricher.enrichDocumentsByKeyword(documents);
        simpleVectorStore.add(documentList);
        return simpleVectorStore;

    }
}

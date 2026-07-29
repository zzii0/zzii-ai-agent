package com.nylg.zziiaiagent.demo.invoke;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

public class DashScopeDemo {
    
    public static void main(String[] args) {
        // 从环境变量获取 API Key
        //String apiKey = testApiKey.API_KEY;
        
        // API URL
        String url = "https://dashscope.aliyuncs.com/api/v1/services/aigc/text-generation/generation";
        
        // 构建请求体
        JSONObject requestBody = new JSONObject();
        requestBody.put("model", "qwen-plus");
        
        // 构建 input.messages
        JSONObject input = new JSONObject();
        JSONArray messages = new JSONArray();
        
        JSONObject systemMsg = new JSONObject();
        systemMsg.put("role", "system");
        systemMsg.put("content", "You are a helpful assistant.");
        messages.put(systemMsg);
        
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "你是谁？");
        messages.put(userMsg);
        
        input.put("messages", messages);
        requestBody.put("input", input);
        
        // 构建 parameters
        JSONObject parameters = new JSONObject();
        parameters.put("result_format", "message");
        requestBody.put("parameters", parameters);
        
        // 发送请求
        String responseBody = HttpRequest.post(url)
                //.header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .body(requestBody.toString())
                .execute()
                .body();
        
        System.out.println("响应结果：" + responseBody);
        
        // 解析响应（可选）
        JSONObject response = JSONUtil.parseObj(responseBody);
        System.out.println("解析后的响应：" + response);
    }
}
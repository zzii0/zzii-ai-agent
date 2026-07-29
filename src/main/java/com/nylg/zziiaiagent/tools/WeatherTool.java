package com.nylg.zziiaiagent.tools;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

@Slf4j
public class WeatherTool {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long INITIAL_WAIT_TIME_MS = 2000;
    private static final int TIMEOUT_MS = 10000;

    private static final String AMAP_WEATHER_API_URL = "https://restapi.amap.com/v3/weather/weatherInfo";

    private final String apiKey;

    public WeatherTool(String apiKey) {
        this.apiKey = apiKey;
    }

    @Tool(description = """
            获取指定城市当天的天气预报信息。
            当需要查询某个城市的实时天气或当天天气情况时使用此工具。
            
            注意：
            - 提供中文城市名称，如：北京、上海、广州、深圳
            - 返回当天的实时天气信息，包括位置、温度、天气状况、湿度、风向、更新时间
            - 如果查询失败会自动重试最多3次
            - 支持国内大部分城市
            
            示例用法：
            getWeather(city="北京")
            getWeather(city="上海")
            getWeather(city="广州")
            """)
    public String getWeather(
            @ToolParam(description = "城市名称，如：北京、上海、广州") String city) {

        log.info("开始查询天气: {}, API Key: {}", city, apiKey != null ? "***" + apiKey.substring(apiKey.length() - 4) : "null");

        Callable<String> weatherCallable = () -> {
            Map<String, Object> paramMap = new HashMap<>();
            paramMap.put("key", apiKey);
            paramMap.put("city", city);
            paramMap.put("extensions", "base");

            String response = HttpUtil.get(AMAP_WEATHER_API_URL, paramMap, TIMEOUT_MS);
            log.debug("高德地图天气API原始响应: {}", response);

            JSONObject jsonObject = JSONUtil.parseObj(response);
            String status = jsonObject.getStr("status");

            if (!"1".equals(status)) {
                String info = jsonObject.getStr("info");
                throw new RuntimeException("高德地图API返回错误: " + info + ", 响应: " + response);
            }

            JSONArray lives = jsonObject.getJSONArray("lives");
            if (lives == null || lives.isEmpty()) {
                throw new RuntimeException("未找到城市 [" + city + "] 的天气信息，请检查城市名称是否正确");
            }

            JSONObject live = lives.getJSONObject(0);
            String province = live.getStr("province");
            String cityName = live.getStr("city");
            String weather = live.getStr("weather");
            String temperature = live.getStr("temperature");
            String humidity = live.getStr("humidity");
            String windDirection = live.getStr("winddirection");
            String reportTime = live.getStr("reporttime");

            return String.format("""
                    位置：%s %s
                    天气状况：%s
                    温度：%s°C
                    湿度：%s%%
                    风向：%s
                    更新时间：%s
                    """,
                    province, cityName,
                    weather, temperature,
                    humidity, windDirection,
                    reportTime);
        };

        try {
            String result = RetryerBuilder.<String>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfException()
                    .retryIfResult(r -> r == null || r.isEmpty())
                    .build()
                    .call(weatherCallable);

            log.info("天气查询成功: {}", city);
            return result;

        } catch (RetryException e) {
            log.error("天气查询失败，已达到最大重试次数: {}", city, e);
            return "天气查询失败：已达到最大重试次数（" + MAX_RETRY_ATTEMPTS + "次）。错误：" + e.getMessage();
        } catch (Exception e) {
            log.error("天气查询异常: {}", city, e);
            return "天气查询失败：" + e.getMessage();
        }
    }
}

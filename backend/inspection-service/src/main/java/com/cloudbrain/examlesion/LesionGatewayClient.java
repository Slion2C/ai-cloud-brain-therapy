package com.cloudbrain.examlesion;

import com.cloudbrain.common.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class LesionGatewayClient {
    private final boolean enabled;
    private final String baseUrl,token;
    private final RestClient client;
    private final RestClient healthClient;
    private volatile Map<String,Object> cachedSummary = Map.of();
    private final AtomicLong summaryAt = new AtomicLong(0);
    public LesionGatewayClient(@Value("${cloudbrain.lesion.enabled:false}") boolean enabled,
        @Value("${cloudbrain.lesion.gateway-url:http://127.0.0.1:8096}") String url,
        @Value("${cloudbrain.lesion.token:}") String token) {
        this.enabled=enabled;this.baseUrl=url;this.token=token;
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        factory.setReadTimeout(Duration.ofMinutes(30));
        this.client=RestClient.builder().baseUrl(url).requestFactory(factory).defaultHeader("Authorization","Bearer "+token).build();
        // Health is polled from ordinary status requests. Keep it on a
        // separate fail-fast client so a stopped gateway cannot inherit the
        // 30-minute inference timeout or exhaust request threads.
        var healthFactory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofMillis(500)).build());
        healthFactory.setReadTimeout(Duration.ofSeconds(2));
        this.healthClient=RestClient.builder().baseUrl(url).requestFactory(healthFactory).defaultHeader("Authorization","Bearer "+token).build();
    }
    public boolean enabled(){return enabled;}

    private boolean controlledGateway(){
        try{
            URI uri=URI.create(baseUrl);
            String host=uri.getHost();
            return Set.of("127.0.0.1","localhost","::1","[::1]","lesion-gateway","host.docker.internal").contains(host);
        }catch(IllegalArgumentException ignored){
            return false;
        }
    }

    /**
     * Return the small, safe execution summary exposed by the gateway.  This is
     * deliberately allow-listed and cached so a doctor workspace status poll
     * never blocks on a model health request or leaks deployment paths/tokens.
     */
    public Map<String,Object> runtimeSummary(){
        long now=System.currentTimeMillis();
        if(now-summaryAt.get()<10_000 && !cachedSummary.isEmpty()) return cachedSummary;
        Map<String,Object> fallback=new LinkedHashMap<>();
        fallback.put("executionMode", enabled ? "UNKNOWN" : "DISABLED");
        fallback.put("demoOnly", false);
        fallback.put("runtimeAvailable", false);
        // Status polling must obey the same local gateway boundary as data
        // operations.  Do not send the bearer token to an arbitrary URL from
        // configuration, even when that URL is only being health-checked.
        if(!enabled || token.length()<32 || !controlledGateway()){
            cachedSummary=Map.copyOf(fallback);summaryAt.set(now);return cachedSummary;
        }
        try{
            JsonNode h=healthClient.get().uri("/health").retrieve().body(JsonNode.class);
            for(String key:List.of("executionMode","demoOnly","modelRevision","indexRevision","runtimeAvailable","retrievalExecutionLocation")){
                JsonNode value=h==null?null:h.get(key);
                if(value!=null && !value.isNull()) fallback.put(key, value.isBoolean()?value.booleanValue():value.asText());
            }
        }catch(Exception ignored){/* status remains usable while gateway restarts */}
        cachedSummary=Map.copyOf(fallback);summaryAt.set(now);return cachedSummary;
    }
    public void available(){
        if(!enabled)throw new BusinessException("肺结节工作区尚未启用，可继续使用普通检查资料流程");
        if(token.length()<32)throw new BusinessException("DICOM 网关认证未配置");
        URI uri=URI.create(baseUrl);
        if(!Set.of("127.0.0.1","localhost","::1","[::1]","lesion-gateway","host.docker.internal").contains(uri.getHost()))
            throw new BusinessException("原始 DICOM 只能提交到本地受控网关，不能直接连接租用GPU服务器");
    }
    public JsonNode get(String path){available();try{return client.get().uri(path).retrieve().body(JsonNode.class);}catch(Exception e){throw failure(e);}}
    public JsonNode post(String path,Object body){available();try{return client.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);}catch(Exception e){throw failure(e);}}
    public JsonNode upload(MultipartFile[] files){
        available(); long size=0;
        if(files==null || files.length==0 || files.length>2000)throw new BusinessException("请选择1–2000个DICOM文件或ZIP");
        var body=new LinkedMultiValueMap<String,Object>();
        for(MultipartFile f:files){size+=f.getSize();if(f.isEmpty() || size>2L*1024*1024*1024)throw new BusinessException("单批最多2GB，不接受空文件");body.add("files",f.getResource());}
        try{return client.post().uri("/dicom/import").contentType(MediaType.MULTIPART_FORM_DATA).body(body).retrieve().body(JsonNode.class);}catch(Exception e){throw failure(e);}
    }
    private BusinessException failure(Exception e){
        if(e instanceof BusinessException b)return b;
        if(e instanceof RestClientResponseException r){
            try{String detail=new com.fasterxml.jackson.databind.ObjectMapper().readTree(r.getResponseBodyAsString()).path("detail").asText();
                if(!detail.isBlank())return new BusinessException(detail.substring(0,Math.min(500,detail.length())));
            }catch(Exception ignored){}
        }
        return new BusinessException("影像处理服务不可用或超时；未生成模拟结果，可继续手工填写");
    }
}

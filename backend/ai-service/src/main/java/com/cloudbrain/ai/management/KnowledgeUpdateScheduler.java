package com.cloudbrain.ai.management;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.slf4j.LoggerFactory;

@Configuration
@EnableScheduling
public class KnowledgeUpdateScheduler {
    private final KnowledgeUpdateService service;
    public KnowledgeUpdateScheduler(KnowledgeUpdateService service){this.service=service;}
    @Scheduled(initialDelay=60000,fixedDelay=60000)
    public void tick(){
        try {for(String id:service.due())try{service.check(id);}catch(RuntimeException error){LoggerFactory.getLogger(getClass()).warn("知识来源检查未完成: {}",id);}}
        catch(RuntimeException error){LoggerFactory.getLogger(getClass()).warn("知识更新调度未就绪，请确认数据库迁移和连接");}
    }
}

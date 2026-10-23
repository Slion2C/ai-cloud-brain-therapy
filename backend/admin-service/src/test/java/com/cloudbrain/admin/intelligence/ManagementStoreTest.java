package com.cloudbrain.admin.intelligence;
import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.core.io.ClassPathResource;
import java.time.LocalDate;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class ManagementStoreTest {
    private ManagementStore store;
    @BeforeEach void database(){
        var source=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V29__admin_intelligence.sql")).execute(source);
        store=new ManagementStore(new JdbcTemplate(source));
    }
    @Test void repeatedAcceptanceIsIdempotentAndTaskKeepsEvidence() {
        store.record("finding","DRUGS","补货复核","库存为0","/drugs");
        var task=store.createTask("finding",1L,"管理员",LocalDate.now(),1);
        var same=store.createTask("finding",2L,"另一个管理员",LocalDate.now(),2);
        assertThat(same.id()).isEqualTo(task.id());assertThat(same.ownerId()).isEqualTo(1);
        assertThat(store.tasks()).hasSize(1);assertThat(task.evidence()).isEqualTo("库存为0");
        store.record("finding","DRUGS","补货复核","库存为5","/drugs");
        assertThat(store.insights(java.util.Set.of("finding")).get(0).evidence()).isEqualTo("库存为0");
        assertThatThrownBy(()->store.reject("finding")).isInstanceOf(BusinessException.class);
    }
    @Test void stateMachineRequiresReviewAndChecksVersionBeforeWritingAudit() {
        store.record("f","OVERVIEW","核查","证据","/");var task=store.createTask("f",1L,"管理员",LocalDate.now(),1);
        assertThatThrownBy(()->store.transition(task.id(),0,"COMPLETED","直接完成",1)).isInstanceOf(BusinessException.class);
        store.transition(task.id(),0,"IN_PROGRESS","",1);
        assertThatThrownBy(()->store.transition(task.id(),0,"REVIEW","过期版本",1)).isInstanceOf(BusinessException.class).hasMessageContaining("其他管理员");
        assertThatThrownBy(()->store.transition(task.id(),1,"REVIEW","",1)).isInstanceOf(BusinessException.class);
        store.transition(task.id(),1,"REVIEW","已经处理",1);store.transition(task.id(),2,"COMPLETED","验收通过",2);
        assertThat(store.tasks().get(0).status()).isEqualTo("COMPLETED");assertThat(store.events(task.id())).hasSize(4);
    }
    @Test void sceneChangesCannotOverwriteNewerRevision() {
        var saved=store.saveScene(new ManagementStore.Scene("DRUGS",true,"说明依据",0),1);
        assertThat(saved.revision()).isEqualTo(1);
        assertThatThrownBy(()->store.saveScene(new ManagementStore.Scene("DRUGS",false,"",0),2)).isInstanceOf(BusinessException.class);
        assertThat(store.scene("DRUGS").enabled()).isTrue();
    }
}

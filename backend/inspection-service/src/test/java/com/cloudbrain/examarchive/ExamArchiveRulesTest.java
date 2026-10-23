package com.cloudbrain.examarchive;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Selection;
import com.cloudbrain.common.examai.ExamComparisonContracts.Change;
import com.cloudbrain.doctor.domain.DoctorAccount;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.*;
import static com.cloudbrain.examarchive.ArchiveContracts.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamArchiveRulesTest {
    Metadata metadata(boolean current,String region,String side,String view,String plane,String speed,String gain,boolean confirmed){
        return new Metadata(LocalDateTime.of(2026,current?8:7,1,10,0),"设备时间",region,side,view,"NO",plane,speed,gain,"NO","所选资料","核对事实",confirmed,1);
    }
    @Test void headCtRequiresActualTimeSideWindowAndConfirmation(){
        var a=metadata(false,"头颅","LEFT","脑窗","","","",true);var b=metadata(true,"头颅","LEFT","脑窗","","","",true);
        assertThat(ExamArchiveService.compatibility("HEAD_CT",a,b).status()).isEqualTo("PARTIAL");
        assertThat(ExamArchiveService.compatibility("HEAD_CT",b,a).status()).isEqualTo("INCOMPATIBLE");
        assertThat(ExamArchiveService.compatibility("HEAD_CT",a,metadata(true,"头颅","UNKNOWN","脑窗","","","",false)).missing()).hasSize(2);
        assertThat(ExamArchiveService.compatibility("HEAD_CT",a,metadata(true,"头颅","LEFT","骨窗","","","",true)).status()).isEqualTo("INCOMPATIBLE");
    }
    @Test void ultrasoundDifferentOrgansSidesOrPlanesNeverBecomeComparable(){
        var a=metadata(false,"肝","NA","","纵切","","",true);
        for(var b:List.of(metadata(true,"肾","NA","","纵切","","",true),metadata(true,"肝","LEFT","","纵切","","",true),metadata(true,"肝","NA","","横切","","",true)))
            assertThat(ExamArchiveService.compatibility("ABDOMINAL_US",a,b).status()).isEqualTo("INCOMPATIBLE");
        assertThat(ExamArchiveService.compatibility("ABDOMINAL_US",a,metadata(true,"肝","NA","","纵切","","",true)).reasons()).anyMatch(s->s.contains("多普勒"));
    }
    @Test void ecgCalibrationDifferenceIsExplicitAndMissingCalibrationBlocks(){
        var a=metadata(false,"心脏","NA","十二导联","","25","5",true);
        assertThat(ExamArchiveService.compatibility("ECG_12LEAD",a,metadata(true,"心脏","NA","十二导联","","25","10",true)).reasons()).anyMatch(s->s.contains("校准不同"));
        assertThat(ExamArchiveService.compatibility("ECG_12LEAD",a,metadata(true,"心脏","NA","十二导联","","","",true)).status()).isEqualTo("NEEDS_REVIEW");
    }
    @Test void chestCtCannotCompareDifferentRegions(){
        assertThat(ExamArchiveService.compatibility("CHEST_CT",metadata(false,"右肺上叶","RIGHT","肺窗","","","",true),metadata(true,"左肺下叶","LEFT","肺窗","","","",true)).status()).isEqualTo("INCOMPATIBLE");
    }
    @Test void missingAcquisitionDateIsNeverSubstitutedWithReportDate(){
        var a=metadata(false,"头颅","LEFT","脑窗","","","",true);
        var b=new Metadata(null,"","头颅","LEFT","脑窗","NO","","","","NO","所选切片","所见",true,1);
        assertThat(ExamArchiveService.compatibility("HEAD_CT",a,b).missing()).contains("真实采集时间及来源");
        assertThatThrownBy(()->ExamArchiveService.validateMetadata(b)).isInstanceOf(BusinessException.class);
    }
    Pair pair(long id){return new Pair(new Selection(id,List.of(1),"ORIGINAL_IMAGE","脑窗","头颅"),new Selection(id+100,List.of(1),"ORIGINAL_IMAGE","脑窗","头颅"));}
    Start input(List<Pair> pairs){return new Start(1L,2L,pairs,true,"部分切片",1,1);}
    @Test void explicitPairsRejectDuplicatesAndOverTwentyFourPagesWithoutTruncation(){
        ExamComparisonService.validateInput(input(List.of(pair(1))));
        assertThatThrownBy(()->ExamComparisonService.validateInput(input(List.of(pair(1),pair(1))))).hasMessageContaining("重复");
        assertThatThrownBy(()->ExamComparisonService.validateInput(input(java.util.stream.LongStream.rangeClosed(1,13).mapToObj(this::pair).toList()))).hasMessageContaining("24");
        assertThatThrownBy(()->ExamComparisonService.validateInput(input(List.of(new Pair(new Selection(1L,List.of(),"ORIGINAL_IMAGE","",""),pair(1).current()))))).hasMessageContaining("页码");
    }
    @Test void resultRequiresValidEvidenceOnBothSides(){
        var bad=new Change("脑","INDETERMINATE","所见","所见","无法判断","IMAGE",List.of("101:1"),List.of("1:1"),"缺图");
        assertThatThrownBy(()->ExamComparisonService.validateChanges(List.of(bad),input(List.of(pair(1))))).hasMessageContaining("来源");
    }
    @Test void nonExamOrDisabledAccountsCannotReadTheArchive(){
        DoctorAccount doctor=mock(DoctorAccount.class);when(doctor.getEnabled()).thenReturn(true);when(doctor.getRoleId()).thenReturn("doctor");
        assertThatThrownBy(()->ExamArchiveService.authorize(doctor)).hasMessageContaining("检查医生");
        when(doctor.getRoleId()).thenReturn("exam");when(doctor.getEnabled()).thenReturn(false);
        assertThatThrownBy(()->ExamArchiveService.authorize(doctor)).isInstanceOf(BusinessException.class);
    }

    @Test void unsupportedCatalogItemsDoNotBecomeHistoryComparisonProfiles(){
        assertThat(ExamArchiveService.archiveProfileOrEmpty(null)).isNull();
        assertThat(ExamArchiveService.archiveProfileOrEmpty("LUMBAR_MRI")).isNull();
        assertThat(ExamArchiveService.archiveProfileOrEmpty("HEAD_CT")).contains("HEAD_CT");
    }
}

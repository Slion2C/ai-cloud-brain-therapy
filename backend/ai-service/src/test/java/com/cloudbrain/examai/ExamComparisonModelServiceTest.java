package com.cloudbrain.examai;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.examai.ExamComparisonContracts.*;
import com.cloudbrain.common.examai.ExamProfile;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamComparisonModelServiceTest {
    final ExamModelClient model=mock(ExamModelClient.class);
    final ObjectMapper json=new ObjectMapper();
    final ExamComparisonModelService service=new ExamComparisonModelService(model,json);
    ImageInput image(long id,String purpose){return new ImageInput(new Source(id+":1",id,1,purpose,"brain","brain"),"data:image/png;base64,aGVsbG8=","");}
    Request request(ExamProfile profile,String purpose){return new Request(profile.name(),"prior facts","current facts","selected slices",List.of(new ImagePair(image(1,purpose),image(2,"ORIGINAL_IMAGE"))));}
    Change change(String origin,List<String> before,List<String> after){return new Change("brain","INDETERMINATE","limited","limited","Cannot compare",origin,before,after,"Incomplete coverage");}
    @ParameterizedTest @EnumSource(ExamProfile.class)
    void allProfilesSendBothActualImagesWithSeparateEvidence(ExamProfile profile){
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new Response(List.of(change("IMAGE",List.of("1:1"),List.of("2:1"))))));
        assertThat(service.compare(request(profile,"ORIGINAL_IMAGE")).changes()).hasSize(1);
        verify(model).vision(contains(profile.rules()),argThat(parts->parts.stream().filter(p->"image_url".equals(p.get("type"))).count()==2&&parts.toString().contains("PREVIOUS")&&parts.toString().contains("CURRENT")));
    }
    @Test void rejectsInventedOrSwappedReferences(){
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new Response(List.of(change("IMAGE",List.of("2:1"),List.of("1:1"))))));
        assertThatThrownBy(()->service.compare(request(ExamProfile.HEAD_CT,"ORIGINAL_IMAGE"))).isInstanceOf(BusinessException.class).hasMessageContaining("来源");
    }
    @Test void existingReportCannotMasqueradeAsIndependentImageReading(){
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new Response(List.of(change("IMAGE",List.of("1:1"),List.of("2:1"))))));
        assertThatThrownBy(()->service.compare(request(ExamProfile.HEAD_CT,"EXISTING_REPORT"))).hasMessageContaining("误标");
    }
    @Test void providerFailureNeverGeneratesFallback(){
        when(model.vision(anyString(),anyList())).thenThrow(new BusinessException("模型连接超时"));
        assertThatThrownBy(()->service.compare(request(ExamProfile.HEAD_CT,"ORIGINAL_IMAGE"))).hasMessageContaining("超时");
    }
    @Test void moreThanSixImagesAreRejectedBeforeCallingProvider(){
        var pair=new ImagePair(image(1,"ORIGINAL_IMAGE"),image(2,"ORIGINAL_IMAGE"));
        assertThatThrownBy(()->service.compare(new Request("HEAD_CT","","","",Collections.nCopies(4,pair)))).hasMessageContaining("6张");
        verifyNoInteractions(model);
    }
}

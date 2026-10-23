package com.cloudbrain.examai;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Selection;
import org.apache.pdfbox.pdmodel.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.io.ByteArrayOutputStream;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamMediaServiceTest {
    final AttachmentStorageService storage=mock(AttachmentStorageService.class);
    final ExamMediaService media=new ExamMediaService(storage);
    ExamAttachment pdf(int pages) throws Exception {
        try(PDDocument doc=new PDDocument();ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            for(int i=0;i<pages;i++)doc.addPage(new PDPage());doc.save(out);
            when(storage.readObject("bucket","file")).thenReturn(out.toByteArray());
        }
        ExamAttachment a=new ExamAttachment(1L,1L,1L,"PDF","bucket","file","scan.pdf","application/pdf",50,"");
        ReflectionTestUtils.setField(a,"id",9L); return a;
    }
    @Test void preservesSelectedPageOrderAndReferences() throws Exception {
        var result=media.prepare(pdf(3),new Selection(9L,List.of(3,1),"ORIGINAL_IMAGE","brain",""),24);
        assertThat(result).extracting(i -> i.source().ref()).containsExactly("9:3","9:1");
        assertThat(result.get(0).dataUrl()).startsWith("data:image/png;base64,");
    }
    @Test void allPagesAboveLimitFailsWithoutTruncation() throws Exception {
        ExamAttachment a=pdf(25);
        assertThatThrownBy(() -> media.prepare(a,new Selection(9L,List.of(),"ORIGINAL_IMAGE","",""),24)).isInstanceOf(BusinessException.class).hasMessageContaining("24");
    }
    @Test void invalidPageAndCorruptPdfFailExplicitly() throws Exception {
        ExamAttachment a=pdf(2);
        assertThatThrownBy(() -> media.preview(a,3)).isInstanceOf(BusinessException.class);
        when(storage.readObject(anyString(),anyString())).thenReturn(new byte[]{1,2,3});
        assertThatThrownBy(() -> media.preview(a,1)).isInstanceOf(BusinessException.class).hasMessageContaining("PDF");
    }
}

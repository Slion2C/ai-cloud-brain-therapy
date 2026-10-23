package com.cloudbrain.examai;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;

@Service
public class ExamMediaService {
    private final AttachmentStorageService storage;
    public ExamMediaService(AttachmentStorageService storage) { this.storage=storage; }
    public record Preview(int pageCount, int page, String dataUrl, String extractedText) {}
    public Preview preview(ExamAttachment attachment, int page) {
        return preview(attachment.getBucketName(),attachment.getObjectKey(),attachment.getMimeType(),page);
    }
    public Preview preview(String bucket,String key,String mime,int page) {
        byte[] data=storage.readObject(bucket,key);
        if ("application/pdf".equals(mime)) {
            try (PDDocument pdf=Loader.loadPDF(data)) {
                checkPdf(pdf); checkPage(page,pdf.getNumberOfPages());
                return new Preview(pdf.getNumberOfPages(),page,render(pdf,page),text(pdf,page));
            } catch(BusinessException e) { throw e; } catch(Exception e) { throw new BusinessException("PDF无法读取，请检查加密或文件损坏"); }
        }
        checkPage(page,1);
        return new Preview(1,1,image(data,mime),"");
    }
    public List<ImageInput> prepare(ExamAttachment attachment, Selection selection, int remaining) {
        byte[] data=storage.readObject(attachment.getBucketName(),attachment.getObjectKey());
        List<ImageInput> units=new ArrayList<>();
        if ("application/pdf".equals(attachment.getMimeType())) {
            try (PDDocument pdf=Loader.loadPDF(data)) {
                checkPdf(pdf);
                List<Integer> pages=selection.pages()==null || selection.pages().isEmpty()
                        ? java.util.stream.IntStream.rangeClosed(1,pdf.getNumberOfPages()).boxed().toList() : selection.pages();
                if(pages.size()>remaining) throw new BusinessException("单次最多24张图片或PDF页面，请明确选择页码范围");
                long encodedBytes=0;
                for(int page:pages) {
                    checkPage(page,pdf.getNumberOfPages()); String dataUrl=render(pdf,page); encodedBytes+=dataUrl.length();
                    if(encodedBytes>96L*1024*1024) throw new BusinessException("所选PDF页面编码后超过96MB，请缩小页码范围");
                    units.add(new ImageInput(source(selection,page),dataUrl,text(pdf,page)));
                }
            } catch(BusinessException e) { throw e; } catch(Exception e) { throw new BusinessException("PDF无法读取，请检查加密或文件损坏"); }
        } else {
            if(remaining<1) throw new BusinessException("单次最多24张图片或PDF页面，请缩小分析范围");
            if(selection.pages()!=null && !selection.pages().isEmpty() && !selection.pages().equals(List.of(1))) throw new BusinessException("图片页码只能为1");
            units.add(new ImageInput(source(selection,1),image(data,attachment.getMimeType()),""));
        }
        return units;
    }
    public static Source source(Selection s,int page) { return new Source(s.attachmentId()+":"+page,s.attachmentId(),page,s.purpose(),s.view(),s.organ()); }
    private void checkPage(int page,int count) { if(page<1 || page>count) throw new BusinessException("PDF或图片页码超出范围"); }
    private void checkPdf(PDDocument pdf) { if(pdf.isEncrypted() || pdf.getNumberOfPages()==0) throw new BusinessException("不支持加密或空PDF"); }
    private String text(PDDocument pdf,int page) throws IOException {
        PDFTextStripper stripper=new PDFTextStripper(); stripper.setStartPage(page); stripper.setEndPage(page);
        String text=stripper.getText(pdf);
        if(text.length()>20000) throw new BusinessException("单页文字过多，请拆分检查报告");
        return text;
    }
    private String render(PDDocument pdf,int page) throws IOException {
        var box=pdf.getPage(page-1).getMediaBox();
        double pixels=(double)box.getWidth()*box.getHeight()*150*150/72/72;
        if(!Double.isFinite(pixels) || pixels>16_000_000) throw new BusinessException("PDF页面尺寸过大，请使用标准页面");
        BufferedImage image=new PDFRenderer(pdf).renderImageWithDPI(page-1,150,org.apache.pdfbox.rendering.ImageType.RGB);
        ByteArrayOutputStream out=new ByteArrayOutputStream(); ImageIO.write(image,"png",out); image.flush();
        return encode(out.toByteArray(),"image/png");
    }
    private String image(byte[] data,String mime) {
        if(!Set.of("image/jpeg","image/png","image/webp").contains(mime)) throw new BusinessException("不支持此图片格式");
        try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext()) throw new BusinessException("图片无法解码，请重新导出");
            var reader=readers.next();
            try { reader.setInput(stream); if((long)reader.getWidth(0)*reader.getHeight(0)>40_000_000) throw new BusinessException("图片分辨率过大，请按保留诊断细节的范围分图上传"); }
            finally { reader.dispose(); }
            return encode(data,mime);
        } catch(BusinessException e) { throw e; } catch(Exception e) { throw new BusinessException("图片无法读取"); }
    }
    private String encode(byte[] bytes,String mime) { return "data:"+mime+";base64,"+Base64.getEncoder().encodeToString(bytes); }
}

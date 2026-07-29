package com.nylg.zziiaiagent.tools;

import cn.hutool.core.io.FileUtil;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.io.image.ImageData;
import com.itextpdf.io.image.ImageDataFactory;
import com.nylg.zziiaiagent.constant.FileConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;

@Slf4j
public class PDFGenerationTool {

    @Tool(description = """
            生成包含文本和图片的PDF文件。
            当需要将文字和图片整合成PDF文档时使用此工具。
            
            注意：
            - 内容使用纯文本格式
            - 图片路径应该是本地文件的完整路径
            - 支持 JPG、PNG 等常见图片格式
            - PDF会自动使用中文字体（支持简体中文）
            - 如果图片下载失败或格式不正确，仍然可以生成只有文字的PDF
            
            示例用法：
            generatePDF(
                fileName="约会计划.pdf",
                content="这是一个浪漫的约会计划...",
                imagePaths=["C:/path/to/image1.jpg", "C:/path/to/image2.jpg"]
            )
            """)
    public String generatePDF(
            @ToolParam(description = "保存的PDF文件名（包含.pdf扩展名）") String fileName,
            @ToolParam(description = "PDF的文本内容") String content,
            @ToolParam(description = "可选：要插入到PDF中的图片路径列表（本地文件路径）", required = false) List<String> imagePaths) {

        String fileDir = FileConstant.FILE_SAVE_DIR + "/pdf";
        String filePath = fileDir + "/" + fileName;

        log.info("开始生成PDF: {}, 包含 {} 张图片", fileName, imagePaths != null ? imagePaths.size() : 0);

        try {
            // 创建目录
            FileUtil.mkdir(fileDir);

            // 创建 PdfWriter 和 PdfDocument 对象
            try (PdfWriter writer = new PdfWriter(filePath);
                 PdfDocument pdf = new PdfDocument(writer);
                 Document document = new Document(pdf)) {

                // 尝试使用中文字体，优先使用 font-asian，回退到系统字体
                PdfFont font;
                PdfFont boldFont;
                try {
                    // 尝试使用 iText 亚洲字体包
                    font = PdfFontFactory.createFont("STSongStd-Light", "UniGB-UCS2-H");
                    boldFont = PdfFontFactory.createFont("STSongStd-Light", "UniGB-UCS2-H");
                    log.info("使用 STSongStd-Light 字体");
                } catch (Exception e) {
                    log.warn("STSongStd-Light 字体不可用，尝试使用系统字体: {}", e.getMessage());
                    try {
                        // Windows 系统字体
                        font = PdfFontFactory.createFont("C:/Windows/Fonts/simhei.ttf", PdfFontFactory.EmbeddingStrategy.PREFER_EMBEDDED);
                        boldFont = PdfFontFactory.createFont("C:/Windows/Fonts/simhei.ttf", PdfFontFactory.EmbeddingStrategy.PREFER_EMBEDDED);
                        log.info("使用 Windows 系统字体 simhei.ttf");
                    } catch (Exception e2) {
                        log.warn("simhei.ttf 不可用，使用 Helvetica 字体（可能不支持中文）: {}", e2.getMessage());
                        // 最后的备选方案
                        font = PdfFontFactory.createFont();
                        boldFont = PdfFontFactory.createFont();
                    }
                }

                document.setFont(font);

                // 添加标题（使用较大字号）
                Paragraph title = new Paragraph(fileName.replace(".pdf", ""))
                        .setFont(boldFont)
                        .setFontSize(18);
                document.add(title);

                // 添加文本内容
                if (content != null && !content.isEmpty()) {
                    Paragraph textParagraph = new Paragraph(content)
                            .setFont(font)
                            .setFontSize(12);
                    document.add(textParagraph);
                }

                // 添加图片到PDF
                if (imagePaths != null && !imagePaths.isEmpty()) {
                    document.add(new Paragraph("\n").setFontSize(6));

                    for (String imagePath : imagePaths) {
                        try {
                            File file = new File(imagePath);
                            if (!file.exists()) {
                                log.info("图片文件不存在: {}", imagePath);
                                continue;
                            }

                            if (file.length() < 1024) {
                                log.warn("图片文件过小，跳过: {}, 大小: {} bytes", imagePath, file.length());
                                continue;
                            }

                            // 使用 ImageIO 读取图片（自动识别实际格式，不依赖文件扩展名）
                            BufferedImage bufferedImage = ImageIO.read(file);
                            if (bufferedImage == null) {
                                log.warn("无法解析图片文件，跳过: {}", imagePath);
                                continue;
                            }

                            // 重新编码为标准 JPEG 字节数据（确保 iText 能正确处理）
                            byte[] imageBytes;
                            try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                                ImageIO.write(bufferedImage, "JPEG", baos);
                                imageBytes = baos.toByteArray();
                            }

                            log.info("成功加载图片: {}, 尺寸: {}x{}, 编码后大小: {} bytes",
                                    imagePath, bufferedImage.getWidth(), bufferedImage.getHeight(), imageBytes.length);

                            ImageData imageData = ImageDataFactory.create(imageBytes);
                            Image image = new Image(imageData);

                            // 调整图片大小以适应页面
                            float pageWidth = pdf.getDefaultPageSize().getWidth() - 72;
                            float imageWidth = image.getImageWidth();

                            if (imageWidth > pageWidth) {
                                float scale = pageWidth / imageWidth;
                                image.scale(scale, scale);
                            }

                            document.add(image);
                            document.add(new Paragraph("\n").setFontSize(6));

                            log.info("成功添加图片到PDF: {}", imagePath);
                        } catch (Exception e) {
                            log.error("添加图片失败: {}, 错误: {}", imagePath, e.getMessage(), e);
                        }
                    }
                }
            }

            log.info("PDF生成成功: {}", filePath);
            return "PDF生成成功！文件路径：" + filePath;
        } catch (IOException e) {
            log.error("PDF生成失败: {}", e.getMessage(), e);
            return "PDF生成失败：" + e.getMessage();
        }
    }


}

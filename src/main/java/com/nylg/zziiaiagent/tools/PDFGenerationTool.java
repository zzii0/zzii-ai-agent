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
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.util.SafePathUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@Slf4j
public class PDFGenerationTool {

    private static final int MAX_CONTENT_CHARS = 200_000;
    private static final int MAX_IMAGES = 20;
    private static final long MIN_IMAGE_BYTES = 1024;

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
                imagePaths=["download/image1.jpg", "download/image2.jpg"]
            )
            """)
    public String generatePDF(
            @ToolParam(description = "保存的PDF文件名（包含.pdf扩展名）") String fileName,
            @ToolParam(description = "PDF的文本内容") String content,
            @ToolParam(description = "可选：要插入到PDF中的图片路径列表（须位于系统 tmp 沙箱内）", required = false) List<String> imagePaths) {

        if (fileName == null || fileName.isBlank()) {
            return ToolResultHelper.blankParam("PDF生成", "文件名");
        }
        String trimmedName = fileName.trim();
        if (!trimmedName.toLowerCase().endsWith(".pdf")) {
            return ToolResultHelper.failure("PDF生成", "文件名必须以 .pdf 结尾");
        }
        if (content != null && content.length() > MAX_CONTENT_CHARS) {
            return ToolResultHelper.failure("PDF生成", "文本内容超过最大限制（" + MAX_CONTENT_CHARS + " 字符）");
        }
        if (imagePaths != null && imagePaths.size() > MAX_IMAGES) {
            return ToolResultHelper.failure("PDF生成", "图片数量超过最大限制（" + MAX_IMAGES + " 张）");
        }

        String fileDir = FileConstant.FILE_SAVE_DIR + "/pdf";
        final Path safePdfPath;
        try {
            safePdfPath = SafePathUtil.resolveUnder(fileDir, trimmedName);
        } catch (BusinessException e) {
            return ToolResultHelper.failure("PDF生成", e.getMessage());
        }
        String filePath = safePdfPath.toString();

        log.info("开始生成PDF: {}, 包含 {} 张图片", trimmedName, imagePaths != null ? imagePaths.size() : 0);

        try {
            FileUtil.mkdir(fileDir);

            try (PdfWriter writer = new PdfWriter(filePath);
                 PdfDocument pdf = new PdfDocument(writer);
                 Document document = new Document(pdf)) {

                PdfFont font;
                PdfFont boldFont;
                try {
                    font = PdfFontFactory.createFont("STSongStd-Light", "UniGB-UCS2-H");
                    boldFont = PdfFontFactory.createFont("STSongStd-Light", "UniGB-UCS2-H");
                    log.info("使用 STSongStd-Light 字体");
                } catch (Exception e) {
                    log.warn("STSongStd-Light 字体不可用，尝试系统中文字体: {}", e.getMessage());
                    font = createFallbackChineseFont();
                    boldFont = font;
                }

                document.setFont(font);

                Paragraph title = new Paragraph(trimmedName.substring(0, trimmedName.length() - 4))
                        .setFont(boldFont)
                        .setFontSize(18);
                document.add(title);

                if (content != null && !content.isEmpty()) {
                    Paragraph textParagraph = new Paragraph(content)
                            .setFont(font)
                            .setFontSize(12);
                    document.add(textParagraph);
                }

                if (imagePaths != null && !imagePaths.isEmpty()) {
                    document.add(new Paragraph("\n").setFontSize(6));

                    for (String imagePath : imagePaths) {
                        try {
                            File file = resolveSandboxImage(imagePath);
                            if (file == null) {
                                log.warn("跳过非法或不存在的图片路径: {}", imagePath);
                                continue;
                            }

                            if (file.length() < MIN_IMAGE_BYTES) {
                                log.warn("图片文件过小，跳过: {}, 大小: {} bytes", imagePath, file.length());
                                continue;
                            }

                            BufferedImage bufferedImage = ImageIO.read(file);
                            if (bufferedImage == null) {
                                log.warn("无法解析图片文件，跳过: {}", imagePath);
                                continue;
                            }

                            byte[] imageBytes;
                            try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                                ImageIO.write(bufferedImage, "JPEG", baos);
                                imageBytes = baos.toByteArray();
                            }

                            log.info("成功加载图片: {}, 尺寸: {}x{}, 编码后大小: {} bytes",
                                    imagePath, bufferedImage.getWidth(), bufferedImage.getHeight(), imageBytes.length);

                            ImageData imageData = ImageDataFactory.create(imageBytes);
                            Image image = new Image(imageData);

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
            return ToolResultHelper.failure("PDF生成", e);
        }
    }

    private PdfFont createFallbackChineseFont() throws IOException {
        String[] candidates = {
                "C:/Windows/Fonts/simhei.ttf",
                "C:/Windows/Fonts/simsun.ttc,0",
                "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
                "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
                "/System/Library/Fonts/PingFang.ttc"
        };
        for (String candidate : candidates) {
            try {
                String path = candidate.contains(",") ? candidate.substring(0, candidate.indexOf(',')) : candidate;
                if (!Files.exists(Paths.get(path))) {
                    continue;
                }
                PdfFont font = PdfFontFactory.createFont(candidate, PdfFontFactory.EmbeddingStrategy.PREFER_EMBEDDED);
                log.info("使用系统字体: {}", candidate);
                return font;
            } catch (Exception ignored) {
                // try next
            }
        }
        log.warn("未找到中文字体，回退 Helvetica（中文可能乱码）");
        return PdfFontFactory.createFont();
    }

    /**
     * 仅允许读取 FILE_SAVE_DIR 沙箱内的图片。
     */
    private File resolveSandboxImage(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        try {
            Path resolved = SafePathUtil.resolveUnderSaveDir(imagePath.trim());
            if (!Files.exists(resolved) || !Files.isRegularFile(resolved)) {
                return null;
            }
            return resolved.toFile();
        } catch (BusinessException e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }
}

package com.nylg.zziiaiagent.util;

import com.nylg.zziiaiagent.constant.FileConstant;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 文件路径安全工具：防止路径穿越（Path Traversal）。
 */
public final class SafePathUtil {

    private SafePathUtil() {
    }

    /**
     * 将相对路径解析到 {@link FileConstant#FILE_SAVE_DIR} 下，并校验不越界。
     *
     * @param relativePath 相对路径（可含子目录）
     * @return 规范化后的绝对路径
     */
    public static Path resolveUnderSaveDir(String relativePath) {
        return resolveUnder(FileConstant.FILE_SAVE_DIR, relativePath);
    }

    /**
     * 将文件名解析到指定目录下，并校验不越界。
     */
    public static Path resolveUnder(String baseDir, String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件路径不能为空");
        }
        if (relativePath.contains("\0")) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "非法文件路径");
        }

        Path base = Paths.get(baseDir).toAbsolutePath().normalize();
        Path resolved = base.resolve(relativePath).normalize();

        if (!resolved.startsWith(base)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "非法文件路径：不允许访问沙箱外目录");
        }
        return resolved;
    }

    /**
     * 校验已有绝对路径是否位于保存目录内（用于 PDF 插图等场景）。
     *
     * @return true 表示安全可用
     */
    public static boolean isUnderSaveDir(String absoluteOrRelativePath) {
        if (absoluteOrRelativePath == null || absoluteOrRelativePath.isBlank()) {
            return false;
        }
        try {
            Path base = Paths.get(FileConstant.FILE_SAVE_DIR).toAbsolutePath().normalize();
            Path target = Paths.get(absoluteOrRelativePath).toAbsolutePath().normalize();
            // 也允许相对路径按 saveDir 解析
            if (!target.startsWith(base)) {
                target = base.resolve(absoluteOrRelativePath).normalize();
            }
            return target.startsWith(base);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 将路径转为规范字符串，失败时抛出业务异常。
     */
    public static String toSafePathString(Path path) {
        try {
            return path.toRealPath().toString();
        } catch (IOException e) {
            // 文件可能尚不存在（写入场景），回退到 normalize 路径
            return path.toAbsolutePath().normalize().toString();
        }
    }
}

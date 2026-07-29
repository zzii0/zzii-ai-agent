package com.nylg.zziiaiagent.task;

import com.nylg.zziiaiagent.constant.FileConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 定时清理tmp目录任务
 */
@Slf4j
@Component
public class TmpDirectoryCleanupTask {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 每10分钟清理一次tmp目录下的所有子目录
     * cron表达式: 0 0/10 * * * ? 表示每10分钟执行一次
     */
    @Scheduled(cron = "0 0/10 * * * ?")
    public void cleanupTmpDirectory() {
        log.info("开始执行tmp目录清理任务 - 时间: {}", LocalDateTime.now().format(DATE_FORMATTER));

        String tmpDirPath = FileConstant.FILE_SAVE_DIR;
        File tmpDir = new File(tmpDirPath);

        if (!tmpDir.exists()) {
            if (tmpDir.mkdirs()) {
                log.info("创建tmp目录: {}", tmpDirPath);
            } else {
                log.warn("创建tmp目录失败: {}", tmpDirPath);
                return;
            }
        }

        if (!tmpDir.isDirectory()) {
            log.warn("tmp路径不是目录: {}", tmpDirPath);
            return;
        }

        File[] subDirs = tmpDir.listFiles(File::isDirectory);
        if (subDirs == null || subDirs.length == 0) {
            log.info("tmp目录下没有子目录需要清理");
            return;
        }
        
        int totalFilesDeleted = 0;
        int totalDirsCleaned = 0;
        
        for (File subDir : subDirs) {
            int deletedCount = deleteFilesInDirectory(subDir);
            totalFilesDeleted += deletedCount;
            totalDirsCleaned++;
            log.info("清理子目录: {}, 删除文件数: {}", subDir.getName(), deletedCount);
        }
        
        log.info("tmp目录清理任务完成 - 清理子目录数: {}, 删除文件总数: {}", 
                totalDirsCleaned, totalFilesDeleted);
    }

    /**
     * 递归删除目录下的所有文件
     *
     * @param directory 要清理的目录
     * @return 删除的文件数量
     */
    private int deleteFilesInDirectory(File directory) {
        if (!directory.exists() || !directory.isDirectory()) {
            return 0;
        }
        
        File[] files = directory.listFiles();
        if (files == null || files.length == 0) {
            return 0;
        }
        
        int deletedCount = 0;
        for (File file : files) {
            if (file.isDirectory()) {
                // 递归删除子目录
                deletedCount += deleteFilesInDirectory(file);
                // 删除空目录
                if (file.delete()) {
                    log.debug("删除空目录: {}", file.getAbsolutePath());
                }
            } else {
                // 删除文件
                if (file.delete()) {
                    log.debug("删除文件: {}", file.getAbsolutePath());
                    deletedCount++;
                } else {
                    log.warn("删除文件失败: {}", file.getAbsolutePath());
                }
            }
        }
        
        return deletedCount;
    }
}
